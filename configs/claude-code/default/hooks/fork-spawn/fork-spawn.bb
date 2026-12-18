#!/usr/bin/env bb
;; Claude Code SessionStart hook (matcher: "fork").
;; Opens the forked session (`claude --resume <session_id>`) in a new place of the
;; terminal the session runs in. Does nothing outside known terminals (see adapters.bb).

(require '[babashka.fs :as fs]
         '[cheshire.core :as json]
         '[clojure.string :as str])

(def here (fs/parent (fs/absolutize *file*)))
(load-file (str (fs/path here "adapters.bb")))

;; Temporary: records each call's input and terminal env, to see what /fork and /branch send.
(def debug-log (fs/path here "debug.log"))
(def debug? false)

(defn log! [m]
  (when debug?
    (spit (str debug-log)
          (str (json/generate-string (assoc m :at (str (java.time.Instant/now)))) "\n")
          :append true)))

(defn title-for [{:strs [session_id session_title]}]
  (if (seq session_title)
    session_title
    (str "fork:" (subs session_id 0 (min 8 (count session_id))))))

(let [input (json/parse-string (slurp *in*))
      env (into {} (System/getenv))
      {:strs [session_id cwd source]} input
      adapter (some #(when ((:detect %) env) %) adapters)]
  (log! {:input input
         :env (into {} (filter (fn [[k _]] (re-find #"^(HC_|TERM)" k)) env))
         :adapter (:name adapter)})
  (when (and adapter (= source "fork") (seq session_id))
    (try
      (let [r ((:spawn adapter) {:session-id session_id
                                 :cwd cwd
                                 :title (title-for input)})]
        (log! {:spawned (:name adapter) :out (str/trim (:out r ""))}))
      (catch Exception e
        (log! {:error (ex-message e)})))))
