# 履歴・動画・会話更新・タスク名の検証手順

[Issue #15](https://github.com/ryuya0124/gemini-microg-patches/issues/15) と [Issue #16](https://github.com/ryuya0124/gemini-microg-patches/issues/16) の比較では Google 17.82.19.ve.arm64、Gemini 1.0.1029085851、microG RE 7.6.1 を使用する。新版では [確認表](../templates/issue-15-16-regression.md) を APK ごとに記入する。

## 標準サービスのない環境

標準サービスを無効にする検証は復元できる専用 AVD に限り、元の状態に戻す。LineageOS で標準サービスが未導入のケースは別に確認する。既存履歴、追加した通常チャット、検索結果から開く Web 由来の会話を区別する。固定済みや Task だけの確認では「すべて」の代わりにならない。
microG のサービス登録は action とパッケージの組み合わせで調べる。Google クローンの起動以降にその UID だけで API エラーを集計し、microG 内部のプロバイダエラーとは分ける。関連する [microG RE #429](https://github.com/MorpheApp/MicroG-RE/issues/429) も確認する。

## 会話更新

Google 17.82.19.ve の v0.3.25 適用 APK と比較対象の同じ Google APK を用意する。Android SDK 36、JDK 21、セットアップ済みのツール、テスト用エミュレータが必要。

```sh
scripts/emulator/test-conversation.sh emulator-5554 8219 before.apk after.apk
```

履歴と返信の受信処理に挿入されたメソッドへ合成データを渡す。英語の新旧二種と日本語、動作コード違い、本文違い、別のタイトル、元の応答が変化しないことを確認する。実際の会話への送受信は別途試す。別の版では JSON の受信クラス・フィールド・ビットを確認してからプローブを移植する。

## 動画と最近使ったアプリ

動画はモデル・アカウントをそろえてテンプレート一覧、カテゴリ、縦横比を別々に記録する。カードの種類や件数は固定しない。デバッグでは表示処理に渡る件数だけを集計し、本文・URL・アカウント情報を残さない。

Gemini を終了し、ランチャーから再度開く。履歴の実体となる Activity のラベルと、Android の taskDescription の label を確認する。ランチャーのアプリ情報メニューにはホスト側パッケージの名前が表示される場合がある。One UI 上でタスクカードの見出しも別途確認する。
