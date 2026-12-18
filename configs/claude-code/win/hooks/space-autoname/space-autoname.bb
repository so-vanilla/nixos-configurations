#!/usr/bin/env bb
;; Claude Code UserPromptSubmit hook (async).
;; Names the Herdr space this session runs in after what the conversation is about,
;; asking Haiku (`claude -p`). Runs on prompts 1, 2, 3, then every 5th.
;;
;; - Haiku sees the exchange itself (prompts and replies, no tool calls) and titles
;;   what is being done at the latest point.
;; - Count: the session's own prompts, read from its transcript (no state kept).
;; - The last title it set is kept as a label on the Herdr terminal
;;   (`autoname.title`). If the space's name no longer matches it, the person renamed
;;   the space by hand, and this hook leaves it alone from then on.
;; - Does nothing outside Herdr (no HC_TERMINAL_ID) or inside its own `claude -p`.

(require '[babashka.fs :as fs]
         '[babashka.process :as p]
         '[cheshire.core :as json]
         '[clojure.string :as str])

(def guard-env "SPACE_AUTONAME_CHILD")
(def title-label "autoname.title")
(def max-title 24)
;; WSL local: Windows版Herdrは herdr-app.exe としてPATHにある
(def herdr-app (some-> (or (fs/which "herdr-app") (fs/which "herdr-app.exe")) str))

(def here (fs/parent (fs/absolutize *file*)))
(def debug? false)
(defn log! [m]
  (when debug?
    (spit (str (fs/path here "debug.log"))
          (str (json/generate-string (assoc m :at (str (java.time.Instant/now)))) "\n")
          :append true)))

(defn due? [n]
  (or (<= 1 n 3) (zero? (mod n 5))))

;; --- transcript -----------------------------------------------------------

(defn prompt-text
  "The person's own words in a transcript line, or nil (tool results, meta,
  slash commands, command output, compaction summaries)."
  [{:strs [type isMeta isSidechain isCompactSummary message]}]
  (when (and (= type "user") (not isMeta) (not isSidechain) (not isCompactSummary))
    (let [content (get message "content")
          text (cond
                 (string? content) content
                 (sequential? content)
                 (->> content
                      (filter #(= "text" (get % "type")))
                      (map #(get % "text"))
                      (str/join "\n")))]
      (when (and (seq (str/trim (or text "")))
                 (not (str/starts-with? (str/triml text) "<"))
                 (not (str/starts-with? (str/triml text) "[Request interrupted")))
        text))))

(defn reply-text
  "Claude's visible reply in a transcript line (text blocks only: no thinking,
  tool calls or tool results), or nil."
  [{:strs [type isSidechain message]}]
  (when (and (= type "assistant") (not isSidechain))
    (let [content (get message "content")
          text (when (sequential? content)
                 (->> content
                      (filter #(= "text" (get % "type")))
                      (map #(get % "text"))
                      (str/join "\n")))]
      (when (seq (str/trim (or text ""))) text))))

(defn entry [line]
  (try
    (let [m (json/parse-string line)]
      (if-let [t (prompt-text m)]
        {:role :user :text t}
        (when-let [t (reply-text m)] {:role :assistant :text t})))
    (catch Exception _ nil)))

(defn conversation
  "The exchange so far, oldest first: [{:role :user|:assistant, :text}]."
  [transcript-path]
  (if (and (seq transcript-path) (fs/exists? transcript-path))
    (with-open [r (clojure.java.io/reader transcript-path)]
      (doall (keep entry (line-seq r))))
    []))

;; --- herdr ------------------------------------------------------------------

(defn sh-out [& args]
  (let [r (apply p/shell {:out :string :err :string :continue true} args)]
    (when (zero? (:exit r)) (:out r))))

(defn terminal-info [tid]
  (some-> (sh-out "hc" "get" tid "--json") (json/parse-string)))

(defn space-name [space-id]
  (some->> (sh-out herdr-app "ls") (json/parse-string)
           (#(get % "spaces"))
           (some #(when (= space-id (get % "id")) (get % "name")))))

;; --- haiku ------------------------------------------------------------------

(defn clip [s n] (if (> (count s) n) (str (subs s 0 n) "…") s))

;; Safety cap on what is sent: the newest part of the exchange wins.
(def max-chars 60000) ; WSL local: 400000 だと日本語でHaikuのcontextを超えうる

(defn render [entries]
  (let [s (->> entries
               (map (fn [{:keys [role text]}]
                      (str (if (= role :user) "User" "Assistant") ": " (str/trim text))))
               (str/join "\n\n"))]
    (if (> (count s) max-chars) (subs s (- (count s) max-chars)) s)))

(defn ask-title [entries current]
  (let [body (str "次の <conversation> ブロックは、ある Claude Code セッションのやりとりです（古い順）。\n"
                  "最後の時点でやっていることを、" max-title " 文字以内のタイトルにしてください。\n"
                  "- ユーザーと同じ言語の名詞句\n"
                  "- 記号や引用符、説明を付けず、タイトルだけを1行で出力\n"
                  (when (seq current)
                    (str "- 現在のタイトルは「" current "」。まだ合っていれば、そのまま同じ文字列を返す\n"))
                  "\n<conversation>\n" (render entries) "\n</conversation>\n")
        r (p/shell {:out :string :err :string :continue true :in body
                    :extra-env {guard-env "1"}}
                   ;; No Claude Code system prompt, tools, MCP or settings: ~1k tokens
                   ;; of overhead instead of ~32k.
                   "claude" "-p" "--model" "haiku" "--no-session-persistence"
                   "--system-prompt" "You write short titles for coding sessions."
                   "--tools" "" "--strict-mcp-config" "--setting-sources" "")]
    (when (zero? (:exit r))
      (let [t (-> (:out r) str/trim str/split-lines first (or "")
                  (str/replace #"^[\"'「『]+|[\"'」』]+$" "") str/trim)]
        (when (seq t) (clip t max-title))))))

;; --- main -------------------------------------------------------------------

(let [env (System/getenv)
      tid (get env "HC_TERMINAL_ID")]
  (when (and (seq tid) (not (get env guard-env)) (fs/which "hc") herdr-app)
    (let [{:strs [transcript_path prompt]} (json/parse-string (slurp *in*))
          past (vec (conversation transcript_path))
          last-prompt (some->> (rseq past) (some #(when (= :user (:role %)) (:text %))) str/trim)
          ;; The prompt being submitted may or may not be in the transcript yet.
          entries (if (and (seq prompt) (not= (str/trim prompt) last-prompt))
                    (conj past {:role :user :text prompt})
                    past)
          n (count (filter #(= :user (:role %)) entries))]
      (log! {:n n :due (due? n)})
      (when (due? n)
        (let [info (terminal-info tid)
              labels (get info "labels")
              space-id (get labels "herdr.space")
              last-auto (get labels title-label)
              current (some-> space-id space-name)]
          (log! {:space space-id :current current :last-auto last-auto})
          (when (and space-id
                     ;; Renamed by hand since we last named it: leave it alone.
                     (or (nil? last-auto) (= last-auto current)))
            (when-let [title (ask-title entries (when last-auto current))]
              (log! {:title title})
              (when (not= title current)
                (when (sh-out herdr-app "do" "space.rename" "--id" space-id "--name" title)
                  (sh-out "hc" "label" tid (str title-label "=" title)))))))))))
