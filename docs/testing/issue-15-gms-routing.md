# Issue #15 の Google APK と microG RE の接続先

[報告 #15](https://github.com/ryuya0124/gemini-microg-patches/issues/15) / [MicroG-RE #429](https://github.com/MorpheApp/MicroG-RE/issues/429) / [画面とキャッシュの検証](issues-15-16.md)

## 切り分け

#15 のログにあるのは Google 側の Phenotype.API と ClearcutLogger.API の API_UNAVAILABLE（17）。People.API の接続失敗は掲載されていない。
#429 は microG 側で設定を反映した後の変更通知が失敗する問題。サービスの接続に成功しても発生し得る。2 件を同じエラーとして扱わない。

### Google 側

17.82.19.ve.arm64（301847980）で比較。数値は全 classes*.dex 内の直接の文字列読み出し命令の個数。左が標準 GMS 名、右が microG 名。

| 対象 | v0.3.25 | v0.3.26-dev.2 / dev.3 |
| --- | --- | --- |
| パッケージ名そのもの | 0 / 119 | 0 / 119 |
| Phenotype の authority | 0 / 3 | 0 / 3 |
| Phenotype の content URI | 0 / 1 | 0 / 1 |
| Phenotype の service.START | 1 / 0 | 0 / 1 |
| Clearcut Logger の service.START | 1 / 0 | 0 / 1 |
| People の service.START | 1 / 0 | 1 / 0 |

- v0.3.25 の書き換え漏れは Phenotype と Clearcut Logger の起動アクション。dev.1 から対処。dev.3 の BaseGmsClient.I() は `app.revanced.android.gms` を返す。People の起動アクションは標準名のままでも下記のとおり解決する。People の標準名の authority や content URI を直接使う命令は検出されなかった。
- Binder のインターフェース名、追加データのキー、診断文にも標準名が残る。これらは接続先と区別する。別サービスの Clearcut Sampler は両名とも解決せず、People の連絡先同期用 THIRD_PARTY_START も 3 版の manifest に見当たらない。アバター取得に使われた証拠はない。
- dev.2 の既定設定で作成済みの 10 APK で同じ検査を実施。17.72.17.ve、17.76.20.ve、17.78.14.ve、17.78.15.sa、17.80.18.sa / ve、17.80.19.ve、17.82.15.sa / ve、17.82.19.ve が通過。dev.3 は 17.82.19.ve のみ検査。v0.3.25 では 2 件の漏れを検出して失敗することも確認。
- この検査の範囲は直接の文字列参照。実行時の文字列組み立て、サーバー応答、個別のアカウントでの実際の呼び出しは別途確認する。

### 標準 GMS のない Android 14 / API 34

AOSP arm64 の専用エミュレータ、ユーザー 0、アカウントなし。microG RE 7.6.1、7.6.2-dev.5、7.6.2 をそれぞれ単独で導入し、独立したテストアプリで同じ結果を確認。サービスの検索対象は `app.revanced.android.gms` に限定。

| 操作 | 標準 GMS 名 | microG 名 |
| --- | --- | --- |
| People 起動先の検索 | microG PeopleService | microG PeopleService |
| Phenotype 起動先の検索 | なし | microG PhenotypeService |
| Clearcut Logger 起動先の検索 | なし | microG ClearcutLoggerService |
| Phenotype プロバイダの検索 | なし | app.revanced.android.gms |
| テスト用 URI への notifyChange | SecurityException | 成功 |

microG RE 3 版の PhenotypeDatabase.publishCommittedConfiguration は `com.google.android.gms.phenotype` を Uri.Builder.authority に渡し、パッケージ名をパスに追加して ContentResolver.notifyChange を呼ぶ。公開プロバイダは `app.revanced.android.gms.phenotype`。テストアプリから標準名で通知すると #429 と同じ `Failed to find provider com.google.android.gms.phenotype for user 0` が発生した。Google / Gemini の MPP は microG APK 内の通知先を変更しない。

## 再実行

プロジェクトのビルド用ツールを用意する。端末テストには JDK、Android SDK 36、build-tools 36.0.0、adb、zip が必要。標準 GMS なしの使い捨て Android 14 AVD に検査対象の microG RE を導入して実行する。テストアプリは終了時に削除する。

```sh
scripts/verify-gms-routing.sh /path/to/patched-google.apk
scripts/emulator/test-gms-routing.sh emulator-5666
```

## 残る確認

再現できたのは通知処理単体。LineageOS 21 上でのログイン後の同期、「すべて」が空になる現象、検索結果を開けない現象、写真の欠落との因果関係は未確定。dev.2 の OneGoogle 写真取得の代替処理は別経路。次は同じ端末とアカウントで、一覧の更新、検索結果の選択、写真の読み込みを分け、各操作の直前直後で Google 側の 17、microG 側の通知例外、OneGoogle の読み込みエラーを照合する。アカウント名、会話本文、URI のパス、認証情報は記録しない。

## microG を変更しない場合の対応範囲

- 7.6.1、7.6.2-dev.5、7.6.2 の PhenotypeDatabase.commitConfiguration は通常の成功経路で DB トランザクションを終了してから戻る。ExtensionsKt.commitPhenotypeConfiguration にはその戻り後に publishCommittedConfiguration を呼ぶ経路がある。通知失敗から保存失敗までは断定できない。通知の前に常に新しい設定が保存されるとも限らない。エラーコード 8 の一律成功扱いはしない。
- Google 17.82.19.ve の dev.3 適用済み APK で、Lfcck;->b() はプロバイダと所有パッケージが一致しても ApplicationInfo の FLAG_SYSTEM または FLAG_UPDATED_SYSTEM_APP がなければ、そのプロバイダから値を取得しない。dev.2 適用済み 10 APK でも Phenotype の authority を含むクラスに同じフラグマスクと resolveContentProvider 呼び出しを確認した。RouteProbe の microG.systemOrUpdatedSystemApp は標準 GMS なしの Android 14 に通常インストールした上記 3 版でいずれも false。これは特定の読み込み経路の制約であり、他の API や #15 の画面が必ずこの経路を通る証拠ではない。
- したがって設定の再読込だけで解決すると仮定しない。既存の分割取得（GeminiTaskHistoryPatch）と写真用の代替ローダー（AccountAvatar）で各機能を個別に扱う。これらの動作確認は Android 12 / 17。標準 GMS なしの 14 では今回ログイン後の画面を検証していない。
- 検索から開けない場合は、同じ通常チャットを一覧から開いた場合と検索から開いた場合で、会話取得の成否、画面遷移、入力欄の有無、モバイル非対応の応答の有無を比較する。dev.3 の Google 17.82.19.ve と Gemini 361 のリソース文字列出力、Google 元 APK の DEX 文字列では該当の英語文面を検出できなかった。Google のリソース取得時に aapt2 の警告があり、これだけでサーバー由来とは判定できない。
