# 設定資材の出典

初版は、既存リポジトリの宣言と2026-09-30時点のmacOS配置を照合して作成した。
work実機の配置は未取得。work版は既存Home Managerの宣言に基づき、Gitのidentityはユーザー指定のプライベート初期値とする。

| 資材 | 出典・変更 |
|---|---|
| Git / Fish | 保存した `nixos-configuration/home-manager/programs/` とmacOS生成結果。OS・work差分を移植し、Nix専用機能・direnvを除去 |
| AeroSpace | 既存リポジトリの `aerospace.toml` を内容変更なしで保存 |
| Zed macOS / Windows | 既存リポジトリの4ファイルを保存。Windows版は2026-12-18時点の `%APPDATA%\Zed` の内容へ更新。Windows自動配置は対象外 |
| bat / btop / eza / Fishのテーマ | 現在配置されているCatppuccin Latte資材を保存。btop設定・ezaテーマの末尾の空行だけ正規化 |
| GPG / VS Code / marksman | 既存の宣言またはmacOS生成結果に基づく通常の設定ファイル |
| Claude Code / Codex | 保存した `flake-my-claude` の指示・Skills。Claude Codeの宣言済みskillOverridesも移植 |
| Herdr | 2026-12-14時点の `~/.config/herdr-app` から、自作の `keyboard` レイアウト・`keyboard-*` mod・`keys.json` を保存。アプリが書き出す `jsconfig.json`・`*.d.ts` は除外。Windows版 `keys.json` はcmdをaltへ置き換えたもので、自動配置は対象外。2026-12-18にWindows版の `keyboard-sheet-pane`・`tab-new-before` mod、`main-edited` レイアウト、`keys.json`・`settings.json`（`wsl` はこのPCのdistro名）を取り込み。2026-12-25にWindows版の `keyboard-better` レイアウトと `keys.json` を取り込み。このレイアウトが使う外部modは同梱せず、取得手順とローカル修正のpatchだけを保存。同日、`keyboard-better` レイアウトとpatchを `shared/` へ移し、macOS版 `keys.json` にaltをcmdへ置き換えて反映 |
| herdr-core | WSL実機の `~/.config/herdr-core/templates` と、Windows版 `herdr-app.exe` を呼ぶ `~/.local/bin/herdr-app` を保存。templateはmacOSにも配置 |
| Claude Code space-autoname hook | Herdrのスペース名をHaikuで付けるUserPromptSubmit hook。新規作成 |
| Claude Code fork-spawn hook | `/fork`した会話をHerdrの同じスペースの新しいタブで`claude --resume`するSessionStart hook。既存の`~/.claude`から移植 |
| Claude Code win division | WSL実機の `~/.claude` から、`herdr-app.exe` 対応・同一space内tabでのfork・worktree-label／session-autoname hookを含むsettings・hooksを移植。OTELのenv（APIキー）・autoMode・statusLineの絶対パスは除外 |
| Claude Code default division | 2026-12-19にwin divisionからworktree-label・session-autoname hookと、同一space内tabでのforkを移植。space-autoname hookはファイルを残し、settingsでの登録を外した |
| Claude Code keybindings | 実機の `~/.claude/keybindings.json` を保存 |
| Claude Code statusline | Codex風のstatusLineスクリプト。既存の`~/.claude`から移植 |
| Pure | 現在導入されているPureのfunctions・conf.dを同梱。Nix prompt専用関数とその呼び出し・既定値を削除 |

Pureの取得元は [pure-fish/pure](https://github.com/pure-fish/pure)。同梱版のversionは `fish/vendor/pure/conf.d/pure.fish`、ライセンスは `fish/vendor/pure/LICENSE` を参照。
Pureの更新・アンインストールにはFisherを使わず、この同梱資材とmanifestを変更して再配置する。

Catppuccin資材の出典とライセンス:

- [bat](https://github.com/catppuccin/bat): `bat/LICENSE.catppuccin`
- [btop](https://github.com/catppuccin/btop): `btop/LICENSE.catppuccin`
- [eza](https://github.com/catppuccin/eza): `eza/LICENSE.catppuccin`
- [Fish](https://github.com/catppuccin/fish): `fish/LICENSE.catppuccin`

スクリプトは配備時にこれらをダウンロードしない。
