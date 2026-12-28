---
name: lazy-compact
description: 残すべき内容を handoff ファイルに書き出してから、このセッション自身に hc 経由で指示付きの /compact を実行させる。ユーザーが lazy-compact を呼んだとき、または「引き継ぎを残して compact して」のように compact の実行を頼んだときに使う。頼まれていないのに、context が長いという理由だけでは使わない。
---

# lazy-compact

hc の端末で動くメインセッション用。sub-agent からは使わない。引数があれば、compact 後に重視することとして扱う。

## 1. handoff を書く

置き場所は repository root の `.local/handoff-<短い作業名>.md`。書く前に `.local/` が追跡されておらず、root-anchored で ignore されていることを確認する。git の外では scratchpad に置く。同じ作業の handoff があれば更新する。

要約で失われると困るもの、読み直しても復元できないものを正確に書く。

1. 目的と完了条件
2. ユーザーの指示、制約、許可した操作と禁止した操作（言い回しが効くものは原文）
3. 決定とその理由、却下した案
4. 現状: 済んだこと、未完了、未検証、返事待ち
5. 次の一手
6. 正確な値: path、branch、PR や issue の URL、端末 ID、子エージェント、実行中のプロセス、コマンド

repository や issue に既にある内容は写さず、場所を書く。secret は書かない。

## 2. compact の指示を組む

要約に残す内容の指示を書く。handoff の複写ではなく、次の作業に必要な理解を厚くする。

- 最初に handoff の絶対パスを挙げ、「再開したら最初に読む」と書く。
- 厚く残すもの: 作業の背景と経緯、調査で分かった構造と根拠、失敗した方法とその原因、ユーザーの好みと訂正。
- 落としてよいもの: ファイルやコマンド出力の全文、解決済みの脇道。
- 再開後にすること（続行するか、指示を待つか）を書く。許可を広げる文にしない。

## 3. 送る

`<skill>` はこの skill のディレクトリ。改行は空白にまとめて送られる。

```sh
python3 <skill>/scripts/self_compact.py <<'PROMPT'
（組んだ指示）
PROMPT
```

- `hc send "$HC_TERMINAL_ID"` を直接使わない。`/fork` したセッションでは `$HC_TERMINAL_ID` が親などの別の端末を指し、そちらが compact される。
- script が失敗したら別の端末 ID を推測せず、指示を `/compact ...` の形でユーザーに渡して手で実行してもらう。
- 送る前に handoff のパスをユーザーに伝える。送信に成功したら、ツールを呼ばずに turn を終える。`/compact` は turn の終了後に実行される。
