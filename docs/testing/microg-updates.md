# microG RE の更新案内

Google 側の既定パッチ MicroG Account Permissions から呼び出す。Gemini ランチャー側の更新は不要。公開済みの v0.3.21 には含まれない。

## 判定と再確認

- 同じプロファイルの有効な app.revanced.android.gms の versionName と MorpheApp/MicroG-RE の GitHub Releases 最新安定版タグを数値で比較する。固定の最低版は設けない。タグは v 付きも可。0.x 系、形式不明、公開前、プレリリースは対象外。
- Gemini の MainActivity 作成時に別スレッドで確認する。成功時は24時間キャッシュし、失敗時は1時間以上あけた次の起動で再試行する。定期実行サービスは使わない。
- Google クローンの morphe_microg_updates に次回判定時刻 next、取得済みの stable、ユーザーが閉じた版 seen を記録する。権限説明中や画面破棄で見えなかった場合は既読にしない。
- 配布元がタグ形式やパッケージ名を変えたら MicrogUpdates.java と scripts/java/VerifyMicrogUpdates.java を見直す。ビルド時に数値比較の境界と不正なタグを検査する。APK ごとの組み込みは VerifyPermissionSetup.kt で確認する。

## 2026-12-12 の検証

Google 対応全10版に既定設定で適用し、各 APK で起動時の呼び出しと更新ダイアログの組み込みを検査した。画面検証にはアカウントのない専用 Android 12 エミュレーターと Google 17.82.19.ve.arm64、Gemini 1.0.1029085851 を使用した。

1. microG RE 7.5.0 から実際の配布先に接続して 7.6.1 が案内され、View update でブラウザーが起動した。Chrome 初期設定以降は未確認。
2. 7.6.1 に更新後は既読情報を消しても同版の案内は出なかった。
3. テスト端末のキャッシュだけを架空の 7.10.0 に変更すると、7.6.1 から更新案内が出た。Not now の後は再起動しても再表示されなかった。
4. キャッシュを空にし通信を切った状態で起動した。取得失敗時は次の試行時刻のみ記録され、誤った版は保存されなかった。

アシスタント表示の試験については [別の記録](assistant-overlay.md) を参照。
