# Herdr

Herdr（`herdr-app`）の設定は `bin/dotfiles` で配置しない。エージェントがこの手順でコピーする。

## 配置

symlinkではなく `cp` で実ファイルを置く。Herdrはmod内の `import` をsymlinkを辿った実体の場所で解決するため、
symlinkにすると `module ./xxx.js resolves outside the application directory` で読み込みに失敗する。

設定フォルダは、macOSが `~/.config/herdr-app/`、Windows版が `%USERPROFILE%\.config\herdr-app\`（WSLからは `/mnt/c/Users/<user>/.config/herdr-app/`）。

| 配置元 | 配置先（設定フォルダ以下） | 対象 |
|---|---|---|
| `macos/keys.json` | `keys.json` | macOS |
| `win/keys.json` | `keys.json` | Windows版 |
| `win/settings.json` | `settings.json` | Windows版のみ。`wsl` はそのPCのdistro名に合わせる。macOSの `settings.json` はアプリが管理し、保存していない |
| `shared/layouts/*.json` | `layouts/` | 両方 |
| `shared/mods/<mod>/` の中身 | `mods/<mod>/` | 両方 |

### 手順

1. 上書きする前に、配置先とrepoの差分を `diff` で確認する。配置先だけが変わっている場合は、アプリ上で編集された可能性がある。上書きせずユーザーに報告し、残す場合はrepoへ書き戻す。
2. 表のファイルだけをコピーする。アプリが書き出す `jsconfig.json`・`*.d.ts`・`layouts/.state/`、同梱modや外部modは消さない。
3. 配置先に古いsymlinkが残っていたら、先にそのsymlinkを `rm` してから `cp` する。symlinkへ `cp` すると、リンク先のrepoのファイルを書き換えてしまう。
4. `rm` や上書きのパスは変数で組み立てず、確認済みの絶対パスを直接書く。
5. 配置したmodごとに `herdr-app check <設定フォルダ>/mods/<mod>` を実行し、`check passed` を確認する。
6. レイアウトを切り替えるときは `herdr-app do layout.switch '{"name":"<レイアウト名>"}'` を使う。

### 設定を変えるとき

1. repoのファイルを編集して配置先へコピーする。アプリ上で編集した場合は、配置先からrepoへコピーして戻す。
2. macOSとWindows版の `keys.json` は、Windows版のaltをmacOSではcmdに置き換えた対応になっている。片方を変えたら、もう片方にも同じ変更を入れる。

## 外部mod

`shared/layouts/keyboard-better.json` は次の外部modを使う。macOS・Windows版のどちらでも、先に導入しておく。
modの本体はこのリポジトリに含めない。配布元から取得し、必要なローカル修正だけを `shared/patches/` で当てる。

| mod | 配布元 | コミット | ローカル修正 |
|---|---|---|---|
| `better-sidebar` | https://github.com/munza/herdr-mods | `35425e6` | `shared/patches/better-sidebar.patch` : 行を巡回する `next-row` / `prev-row` を追加 |
| `better-tabs` | 同上 | `35425e6` | なし |
| `branch-pr` | 同上 | `35425e6` | `shared/patches/branch-pr.patch` : WSLで動かす時に、helperのWindowsパスを `/mnt/<drive>/` に変換。macOSでは何もしない |
| `issues` | https://github.com/stefanoginella/herdr-powertools | `2b4ec19` | なし |

いずれもApache-2.0。`branch-pr` は `gh`（ログイン済み）とGo 1.23以上を使う。Goがなければ `mise exec go@1.23 -- go ...` でもよい。

### 導入

作業用の一時フォルダへcloneし、patchを当ててから設定フォルダの `mods/<mod>/` へコピーする。既存の同名modは上書きされる。

1. `git clone https://github.com/munza/herdr-mods <作業フォルダ>/munza` し、`git -C <作業フォルダ>/munza checkout 35425e6` する。
2. `git -C <作業フォルダ>/munza apply <repo>/configs/herdr/shared/patches/*.patch` でpatchを当てる。
3. `better-sidebar`・`better-tabs`・`branch-pr` それぞれについて、`<作業フォルダ>/munza/<mod>/mods/<mod>/` の中身を `<設定フォルダ>/mods/<mod>/` へコピーする。
4. `branch-pr` のhelperをビルドする: `go -C <作業フォルダ>/munza/branch-pr/helper build -o <設定フォルダ>/mods/branch-pr/bin/herdr-pr .`
   Windows版でもexecはWSL側で動くため、WSLでLinux用にビルドする（`herdr-pr.exe` にしない）。
5. `git clone https://github.com/stefanoginella/herdr-powertools <作業フォルダ>/powertools` し、`git -C <作業フォルダ>/powertools checkout 2b4ec19` する。
6. `<作業フォルダ>/powertools/packages/issues/mods/issues/` の中身を `<設定フォルダ>/mods/issues/` へコピーする。
7. 4つのmodそれぞれで `herdr-app check` を実行する。

更新するときは、コミットを変えてpatchが当たるかを確認し、上の表も直す。
