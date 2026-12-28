#!/usr/bin/env python3
"""このセッション自身の端末へ `/compact <指示>` を送る。指示は stdin から読む。

/fork などの background session では $HC_TERMINAL_ID が別の端末を指すため、
`claude attach <job id>` を実行している端末を逆引きする。特定できなければ送らない。
"""

import json
import os
import subprocess
import sys
from pathlib import Path


def fail(message):
    sys.exit(f"self_compact: {message}（何も送っていない）")


def alive(pid):
    return Path(f"/proc/{pid}").exists() if Path("/proc").is_dir() else True


def session_record(session_id):
    config = Path(os.environ.get("CLAUDE_CONFIG_DIR") or Path.home() / ".claude")
    records = []
    for path in (config / "sessions").glob("*.json"):
        try:
            record = json.loads(path.read_text())
        except (OSError, ValueError):
            continue
        if record.get("sessionId") == session_id and alive(record.get("pid")):
            records.append(record)
    if not records:
        fail("このセッションの記録が見つからない")
    return max(records, key=lambda r: r.get("updatedAt", 0))


def attached_terminals(job_id):
    found = set()
    for proc in Path("/proc").glob("[0-9]*"):
        try:
            argv = (proc / "cmdline").read_bytes().decode(errors="replace").split("\0")
            if argv[1:3] != ["attach", job_id] or Path(argv[0]).name != "claude":
                continue
            env = (proc / "environ").read_bytes().decode(errors="replace").split("\0")
        except OSError:
            continue
        found.update(e.split("=", 1)[1] for e in env if e.startswith("HC_TERMINAL_ID="))
    return sorted(found)


def own_terminal():
    session_id = os.environ.get("CLAUDE_CODE_SESSION_ID") or fail("CLAUDE_CODE_SESSION_ID が無い")
    record = session_record(session_id)
    kind = record.get("kind")
    if kind == "interactive":
        # 呼び出し元の env は別セッション由来のことがあるので、対象プロセスの env を読む。
        if not Path("/proc").is_dir():  # macOS
            return os.environ.get("HC_TERMINAL_ID") or fail("HC_TERMINAL_ID が無い（hc の外）")
        env = Path(f"/proc/{record['pid']}/environ").read_bytes().decode(errors="replace").split("\0")
        found = [e.split("=", 1)[1] for e in env if e.startswith("HC_TERMINAL_ID=")]
        return found[0] if found else fail("HC_TERMINAL_ID が無い（hc の外）")
    if kind == "bg":
        terminals = attached_terminals(record.get("jobId") or session_id[:8])
        if len(terminals) != 1:
            fail(f"このセッションを表示している端末を1つに特定できない: {terminals}")
        return terminals[0]
    fail(f"未対応のセッション種別: {kind}")


def main():
    dry_run = "--dry-run" in sys.argv[1:]
    terminal = own_terminal()
    if dry_run:
        print(terminal)
        return
    instructions = " ".join(sys.stdin.read().split())
    if not instructions:
        fail("compact の指示が空")
    # HC_TERMINAL_ID を外さないと <hc from=...> が付き、slash command にならない。
    env = {k: v for k, v in os.environ.items() if k != "HC_TERMINAL_ID"}
    subprocess.run(["hc", "send", terminal, f"/compact {instructions}"], env=env, check=True)
    print(f"sent to {terminal}")


if __name__ == "__main__":
    main()
