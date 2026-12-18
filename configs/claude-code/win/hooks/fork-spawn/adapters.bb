;; Terminal adapters for fork-spawn.
;; Each adapter is a map:
;;   :name   string
;;   :detect (fn [env]) -> truthy when the Claude session runs inside this terminal
;;   :spawn  (fn [{:keys [session-id cwd title]}]) -> open `claude --resume <id>` somewhere
;; Add a terminal by appending a map to `adapters`. The first matching one wins.

(require '[babashka.fs :as fs]
         '[babashka.process :as p]
         '[cheshire.core :as json])

(defn resume-argv [session-id]
  ["claude" "--resume" session-id])

;; WSL local: Windows版Herdrは herdr-app.exe としてPATHにある
(def herdr-app (some-> (or (fs/which "herdr-app") (fs/which "herdr-app.exe")) str))

;; WSL local: opens the fork as a new tab in the forking session's own space
;; (from its terminal's herdr.space label), not as a new space.
(defn own-space []
  (let [r (p/shell {:out :string :err :string :continue true}
                   "hc" "get" (System/getenv "HC_TERMINAL_ID") "--json")]
    (when (zero? (:exit r))
      (get-in (json/parse-string (:out r)) ["labels" "herdr.space"]))))

(def herdr
  {:name "herdr"
   :detect (fn [env]
             (and (seq (get env "HC_TERMINAL_ID"))
                  herdr-app))
   :spawn (fn [{:keys [session-id cwd title]}]
            (let [space (own-space)]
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
