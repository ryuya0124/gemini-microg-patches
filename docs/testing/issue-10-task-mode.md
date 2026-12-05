# Issue #10のChat / Task切り替えの調査

Google 17.78.14.veとGemini 1.0.1009090390の報告を対象に、Google 17.80.18.veも調べた。どちらのGoogle APKにもTaskモードの送信、画面遷移、候補表示のコードがある。新版は遷移前にアクティブなチャットと利用可否を確認し、候補を受け取る処理には別の条件がある。一部の判定はアカウント側の機能一覧から CAN_ACCESS_REMY または CAN_SEE_CONVERGED_HILLCLIMB を確認する。単一の設定値で切り替えが復旧するという証拠は得られていない。 [Issue #10](https://github.com/ryuya0124/gemini-microg-patches/issues/10)

MicroG-RE 7.4.0にはPhenotypeのサーバー同期がある。再署名した com.google.android.googlequicksearchbox.morphe は、自動登録経路が見る app.morphe. などのプレフィックスにも既知パッケージ表にも一致しない。ここは実署名を比較し、パッケージ名を解決するときにContextを渡さない。実際のAPKでは元のアプリを指すメタデータとPhenotype登録用のアセットが残っている。クライアントが直接登録する経路には、同メタデータを参照する名前解決もある。このため、自動登録の除外まではコードとAPKで確認できるが、報告者の環境で同期が失敗した理由や画面が出ない原因は未確定。7.4.1-dev.8でも、この自動登録の判定は同じだった。 [MicroG-REの同期実装](https://github.com/MorpheApp/MicroG-RE/pull/350) · [登録処理](https://github.com/MorpheApp/MicroG-RE/blob/7.4.0/play-services-core/src/main/kotlin/org/microg/gms/phenotype/PhenotypeRegistrar.kt)

次の検証は、公式AndroidアプリでChat / Taskが出るアカウントを使い、同一バージョンのクローンでPhenotypeの登録・同期結果とTask利用可否を比較する。今回のMacの検証AVDはアカウント登録がなく、確認範囲はログイン前まで。保存するログは登録結果と機能の有無に絞り、アカウント名・トークン・フラグ値全体は含めない。 [関連するmicroGの報告](https://github.com/microg/GmsCore/issues/4043)
