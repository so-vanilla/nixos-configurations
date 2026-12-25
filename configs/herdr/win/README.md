# Windows版Herdrの設定

WSLを「This computer」にしたWindows版Herdr向けの設定。自動配置の対象外なので、手動でコピーする。
外部modの本体はこのリポジトリに含めない。配布元から取得し、必要なローカル修正だけを `patches/` で当てる。

| 配置元 | 配置先（`%USERPROFILE%\.config\herdr-app\` 以下） |
|---|---|
| `keys.json` | `keys.json` |
| `settings.json` | `settings.json` |
| `layouts/`、`../shared/layouts/` | `layouts/` |
| `../shared/mods/` | `mods/` |

## 外部mod

`layouts/keyboard-better.json` は次のmodを使う。先に導入しておく。

| mod | 配布元 | コミット | ローカル修正 |
|---|---|---|---|
| `better-sidebar` | https://github.com/munza/herdr-mods | `35425e6` | `patches/better-sidebar.patch` : 行を巡回する `next-row` / `prev-row` を追加 |
| `better-tabs` | 同上 | `35425e6` | なし |
| `branch-pr` | 同上 | `35425e6` | `patches/branch-pr.patch` : helperのWindowsパスを `/mnt/<drive>/` に変換 |
| `issues` | https://github.com/stefanoginella/herdr-powertools | `2b4ec19` | なし |

いずれもApache-2.0。`branch-pr` はWSL側の `gh`（ログイン済み）とGoを使う。

### 導入（WSLで実行）

`REPO` はこのリポジトリ、`APP` はWindows側の設定フォルダ。既存の同名modは上書きされる。

```sh
REPO=/path/to/nixos-configurations
APP=/mnt/c/Users/<user>/.config/herdr-app
WORK=$(mktemp -d)

git clone https://github.com/munza/herdr-mods "$WORK/munza"
git -C "$WORK/munza" checkout 35425e6
git -C "$WORK/munza" apply "$REPO"/configs/herdr/win/patches/*.patch
for m in better-sidebar better-tabs branch-pr; do
  mkdir -p "$APP/mods/$m"
  cp -r "$WORK/munza/$m/mods/$m/." "$APP/mods/$m/"
done

# execはWSL側で動くため、helperはWindows用ではなくLinux用にビルドする
mkdir -p "$APP/mods/branch-pr/bin"
go -C "$WORK/munza/branch-pr/helper" build -o "$APP/mods/branch-pr/bin/herdr-pr" .

git clone https://github.com/stefanoginella/herdr-powertools "$WORK/powertools"
git -C "$WORK/powertools" checkout 2b4ec19
mkdir -p "$APP/mods/issues"
cp -r "$WORK/powertools/packages/issues/mods/issues/." "$APP/mods/issues/"
```

更新するときは、コミットを変えてpatchが当たるかを確認し、上の表も直す。
