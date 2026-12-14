#!/usr/bin/env bb
;; Claude Code status line, Codex-like: dim items joined by " · ".
;; model effort · dir · branch · context tokens · 5h / weekly limits

(require '[babashka.fs :as fs]
         '[babashka.process :as p]
         '[cheshire.core :as json]
         '[clojure.string :as str])

(def in (json/parse-string (slurp *in*) true))

(defn tilde [path]
  (let [home (System/getProperty "user.home")]
    (if (and path (str/starts-with? path home))
      (str "~" (subs path (count home)))
      path)))

(defn tokens [n]
  (cond
    (nil? n) nil
    (>= n 1000000) (format "%.1fM" (/ n 1e6))
    (>= n 1000) (format "%.1fk" (/ n 1e3))
    :else (str n)))

(defn branch [dir]
  (when (and dir (fs/directory? dir))
    (try
      (let [r (p/shell {:dir dir :out :string :err :string :continue true}
                       "git" "branch" "--show-current")]
        (when (zero? (:exit r)) (not-empty (str/trim (:out r)))))
      (catch Exception _ nil))))

(defn pct [label v]
  (when v (format "%s %d%%" label (Math/round (double v)))))

(let [{:keys [model effort workspace context_window rate_limits cwd]} in
      dir (or (:current_dir workspace) cwd)
      ctx (:total_input_tokens context_window)
      items [(str/join " " (remove nil? [(:display_name model) (:level effort)]))
             (branch dir)
             (when (and ctx (pos? ctx)) (str (tokens ctx) " context"))
             (pct "5h" (get-in rate_limits [:five_hour :used_percentage]))
             (pct "weekly" (get-in rate_limits [:seven_day :used_percentage]))]]
  (print (str "\u001b[2m" (str/join " · " (remove str/blank? items)) "\u001b[0m")))
