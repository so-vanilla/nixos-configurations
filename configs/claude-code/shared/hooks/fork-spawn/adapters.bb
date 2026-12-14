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

(def herdr
  {:name "herdr"
   :detect (fn [env]
             (and (seq (get env "HC_TERMINAL_ID"))
                  (fs/which "herdr-app")))
   :spawn (fn [{:keys [session-id cwd title]}]
            (p/shell {:out :string :err :string}
                     "herdr-app" "do" "space.new"
                     (json/generate-string
                      (cond-> {:name title
                               :argv (resume-argv session-id)
                               :focus false}
                        (seq cwd) (assoc :folder cwd)))))})

(def adapters
  [herdr])
