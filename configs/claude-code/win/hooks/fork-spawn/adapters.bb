;; Terminal adapters for fork-spawn.
;; Each adapter is a map:
;;   :name   string
;;   :detect (fn [env]) -> truthy when the Claude session runs inside this terminal
;;   :spawn  (fn [{:keys [session-id cwd title]}]) -> open `claude --resume <id>` somewhere
;; Add a terminal by appending a map to `adapters`. The first matching one wins.

(require '[babashka.fs :as fs]
         '[babashka.process :as p]
         '[clojure.string :as str]
         '[cheshire.core :as json])

(defn resume-argv [session-id]
  ["claude" "--resume" session-id])

;; WSL local: Windows版Herdrは herdr-app.exe としてPATHにある
(def herdr-app (some-> (or (fs/which "herdr-app") (fs/which "herdr-app.exe")) str))

;; WSL local: opens the fork as a new tab in the forking session's own space
;; (from its terminal's herdr.space label), not as a new space.
;; A /fork session runs under the Claude daemon, so its HC_TERMINAL_ID is the one of
;; whichever terminal started the daemon. Look up the source session's terminal instead.
(def resolver (str (fs/path (fs/home) ".claude/skills/lazy-compact/scripts/self_compact.py")))

(defn source-terminal [session-id]
  (if (not= (System/getenv "CLAUDE_CODE_SESSION_KIND") "bg")
    (System/getenv "HC_TERMINAL_ID")
    (let [state (fs/file (fs/home) ".claude/jobs" (subs session-id 0 8) "state.json")
          parent (when (fs/exists? state)
                   (get (json/parse-string (slurp state)) "forkParentSessionId"))]
      (when parent
        (let [r (p/shell {:out :string :err :string :continue true
                          :extra-env {"CLAUDE_CODE_SESSION_ID" parent}}
                         "python3" "-I" resolver "--dry-run")]
          (when (zero? (:exit r)) (str/trim (:out r))))))))

(defn own-space [session-id]
  (when-let [tid (source-terminal session-id)]
    (let [r (p/shell {:out :string :err :string :continue true} "hc" "get" tid "--json")]
      (when (zero? (:exit r))
        (get-in (json/parse-string (:out r)) ["labels" "herdr.space"])))))

(def herdr
  {:name "herdr"
   :detect (fn [env]
             (and (seq (get env "HC_TERMINAL_ID"))
                  herdr-app))
   :spawn (fn [{:keys [session-id cwd title]}]
            (let [space (own-space session-id)]
              (p/shell {:out :string :err :string}
                       herdr-app "do" "tab.new"
                       (json/generate-string
                        (cond-> {:name title
                                 :argv (resume-argv session-id)
                                 :focus false}
                          space (assoc :space space)
                          (seq cwd) (assoc :folder cwd))))))})

(def adapters
  [herdr])
