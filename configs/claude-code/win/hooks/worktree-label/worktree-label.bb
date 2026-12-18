#!/usr/bin/env bb
;; Claude Code hook (SessionStart / UserPromptSubmit / PostToolUse on Enter|ExitWorktree).
;; WSL local: labels this session's Herdr terminal with the git worktree it works in,
;; so the Agents list (keyboard-sheet-side) can show it.
;;   claude.worktree=<worktree folder name>  in a linked worktree
;;   (label removed)                          in a main checkout or outside git
;; Does nothing outside Herdr (no HC_TERMINAL_ID or no hc).

(require '[babashka.fs :as fs]
         '[babashka.process :as p]
         '[cheshire.core :as json]
         '[clojure.string :as str])

(def label "claude.worktree")

(defn sh-out [& args]
  (let [r (apply p/shell {:out :string :err :string :continue true} args)]
    (when (zero? (:exit r)) (str/trim (:out r)))))

(defn worktree-name
  "The linked worktree's folder name for cwd, or nil."
  [cwd]
  (when (and (seq cwd) (fs/directory? cwd))
    (when-let [out (sh-out "git" "-C" cwd "rev-parse" "--path-format=absolute"
                           "--show-toplevel" "--git-common-dir")]
      (let [[top common] (str/split-lines out)]
        (when (and top common (not= common (str top "/.git")))
          (str (fs/file-name top)))))))

(let [tid (System/getenv "HC_TERMINAL_ID")]
  (when (and (seq tid) (fs/which "hc"))
    (let [{:strs [cwd]} (json/parse-string (slurp *in*))
          want (or (worktree-name cwd) "")
          have (some-> (sh-out "hc" "get" tid "--json") json/parse-string
                       (get-in ["labels" label]))]
      (when (not= want (or have ""))
        (sh-out "hc" "label" tid (str label "=" want))))))
