#!/usr/bin/env bb
;; Claude Code UserPromptSubmit hook: names the Claude session after what the
;; conversation is about, asking Haiku (`claude -p`). Local to this machine.
;;
;; Two registrations, because a hook's `sessionTitle` only takes effect when the hook
;; is synchronous, and asking Haiku takes seconds:
;;   gen   (async)  on prompts 1, 2, 3, then every 5th: asks Haiku, stores the title
;;   apply (sync)   on every prompt: hands a stored title to Claude Code as sessionTitle
;; So a new title shows from the prompt after it was made.
;;
;; A title someone set (--name, /rename, the picker) is kept: if the session's latest
;; `custom-title` isn't the one this hook last applied, it stops for this session.
;; State: state/<session_id>.edn next to this file.

(require '[babashka.fs :as fs]
         '[babashka.process :as p]
         '[cheshire.core :as json]
         '[clojure.edn :as edn]
         '[clojure.string :as str])

(def guard-env "SESSION_AUTONAME_CHILD")
(def max-title 40)
(def max-chars 60000) ; newest part of the exchange sent to Haiku

(def here (fs/parent (fs/absolutize *file*)))

(defn due? [n] (or (<= 1 n 3) (zero? (mod n 5))))

;; --- state ----------------------------------------------------------------

(defn state-file [sid] (fs/path here "state" (str sid ".edn")))

(defn read-state [sid]
  (let [f (state-file sid)]
    (or (when (fs/exists? f) (try (edn/read-string (slurp (str f))) (catch Exception _ nil))) {})))

(defn write-state! [sid m]
  (let [f (state-file sid)]
    (fs/create-dirs (fs/parent f))
    (spit (str (str f ".tmp")) (pr-str m))
    (fs/move (str f ".tmp") f {:replace-existing true :atomic-move true})))

;; --- transcript -------------------------------------------------------------

(defn lines [path]
  (if (and (seq path) (fs/exists? path))
    (with-open [r (clojure.java.io/reader path)] (doall (line-seq r)))
    []))

(defn current-title
  "The session's latest custom title (--name, /rename or a hook), or nil."
  [ls]
  (some (fn [l]
          (when (str/includes? l "\"custom-title\"")
            (try (let [m (json/parse-string l)]
                   (when (= "custom-title" (get m "type")) (get m "customTitle")))
                 (catch Exception _ nil))))
        (reverse ls)))

(defn prompt-text [{:strs [type isMeta isSidechain isCompactSummary message]}]
  (when (and (= type "user") (not isMeta) (not isSidechain) (not isCompactSummary))
    (let [c (get message "content")
          t (cond (string? c) c
                  (sequential? c) (->> c (filter #(= "text" (get % "type"))) (map #(get % "text")) (str/join "\n")))]
      (when (and (seq (str/trim (or t "")))
                 (not (str/starts-with? (str/triml t) "<"))
                 (not (str/starts-with? (str/triml t) "[Request interrupted")))
        t))))

(defn reply-text [{:strs [type isSidechain message]}]
  (when (and (= type "assistant") (not isSidechain))
    (let [c (get message "content")
          t (when (sequential? c) (->> c (filter #(= "text" (get % "type"))) (map #(get % "text")) (str/join "\n")))]
      (when (seq (str/trim (or t ""))) t))))

(defn conversation [ls]
  (keep (fn [l]
          (try (let [m (json/parse-string l)]
                 (if-let [t (prompt-text m)] {:role :user :text t}
                         (when-let [t (reply-text m)] {:role :assistant :text t})))
               (catch Exception _ nil)))
        ls))

;; --- haiku ------------------------------------------------------------------

(defn render [entries]
  (let [s (->> entries
               (map (fn [{:keys [role text]}] (str (if (= role :user) "User" "Assistant") ": " (str/trim text))))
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
        r (p/shell {:out :string :err :string :continue true :in body :extra-env {guard-env "1"}}
                   "claude" "-p" "--model" "haiku" "--no-session-persistence"
                   "--system-prompt" "You write short titles for coding sessions."
                   "--tools" "" "--strict-mcp-config" "--setting-sources" "")]
    (when (zero? (:exit r))
      (let [t (-> (:out r) str/trim str/split-lines first (or "")
                  (str/replace #"^[\"'「『]+|[\"'」』]+$" "") str/trim)]
        (when (seq t) (if (> (count t) max-title) (subs t 0 max-title) t))))))

;; --- main -------------------------------------------------------------------

(defn manual?
  "Someone else named the session: its title is none this hook applied.
  (All of them, not just the last: the transcript may still show the previous one
  while a new one is being applied.)"
  [title {:keys [applied]}]
  (and (some? title) (not (contains? (set applied) title))))

(let [mode (first *command-line-args*)
      {:strs [session_id transcript_path prompt]} (json/parse-string (slurp *in*))]
  (when (and (seq session_id) (not (System/getenv guard-env)))
    (let [st (read-state session_id)]
      (when-not (:off st)
        (let [ls (lines transcript_path)
              title (current-title ls)]
          (if (manual? title st)
            (write-state! session_id (assoc st :off true))
            (case mode
              "apply"
              (when-let [t (:pending st)]
                (when (not= t title)
                  (write-state! session_id (-> st (update :applied (fnil conj []) t) (dissoc :pending)))
                  (println (json/generate-string
                            {:hookSpecificOutput {:hookEventName "UserPromptSubmit" :sessionTitle t}}))))

              "gen"
              (let [past (vec (conversation ls))
                    last-prompt (some->> (rseq past) (some #(when (= :user (:role %)) (:text %))) str/trim)
                    entries (if (and (seq prompt) (not= (str/trim prompt) last-prompt))
                              (conj past {:role :user :text prompt})
                              past)
                    n (count (filter #(= :user (:role %)) entries))]
                (when (due? n)
                  (when-let [t (ask-title entries title)]
                    (when (not= t title)
                      ;; Re-read: apply may have run meanwhile.
                      (write-state! session_id (assoc (read-state session_id) :pending t))))))
              nil)))))))
