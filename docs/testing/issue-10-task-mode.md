# Issue #10のChat / Task切り替えの調査

Google 17.78.14.veとGemini 1.0.1009090390の報告を対象に、Google 17.80.18.veも調べた。どちらのGoogle APKにもTaskモードの送信、画面遷移、候補表示のコードがある。新版は遷移前にアクティブなチャットと利用可否を確認し、候補を受け取る処理には別の条件がある。一部の判定はアカウント側の機能一覧から CAN_ACCESS_REMY または CAN_SEE_CONVERGED_HILLCLIMB を確認する。単一の設定値で切り替えが復旧するという証拠は得られていない。 [Issue #10](https://github.com/ryuya0124/gemini-microg-patches/issues/10)

MicroG-RE 7.4.0にはPhenotypeのサーバー同期がある。再署名した com.google.android.googlequicksearchbox.morphe は、自動登録経路が見る app.morphe. などのプレフィックスにも既知パッケージ表にも一致しない。ここは実署名を比較し、パッケージ名を解決するときにContextを渡さない。実際のAPKでは元のアプリを指すメタデータとPhenotype登録用のアセットが残っている。クライアントが直接登録する経路には、同メタデータを参照する名前解決もある。このため、自動登録の除外まではコードとAPKで確認できるが、報告者の環境で同期が失敗した理由や画面が出ない原因は未確定。7.4.1-dev.8でも、この自動登録の判定は同じだった。 [MicroG-REの同期実装](https://github.com/MorpheApp/MicroG-RE/pull/350) · [登録処理](https://github.com/MorpheApp/MicroG-RE/blob/7.4.0/play-services-core/src/main/kotlin/org/microg/gms/phenotype/PhenotypeRegistrar.kt)

次の検証は、公式AndroidアプリでChat / Taskが出るアカウントを使い、同一バージョンのクローンでPhenotypeの登録・同期結果とTask利用可否を比較する。今回のMacの検証AVDはアカウント登録がなく、確認範囲はログイン前まで。保存するログは登録結果と機能の有無に絞り、アカウント名・トークン・フラグ値全体は含めない。 [関連するmicroGの報告](https://github.com/microg/GmsCore/issues/4043)

## 表示フラグと修正候補

17.78.14.veでは、Phenotypeの assistant.mobile.user にある 45815656 がChat / Taskコントロールの初期化より手前で評価される。この値が偽なら入力欄の切り替え用Viewが非表示になる。実機のMicroG-RE 7.4.0では、この名前空間は公式Googleアプリに紐づく行だけがあり、クローンに紐づく登録と、取得した時点でのアカウント単位の行は確認できなかった。これらの観測だけで当該フラグの同期失敗や報告者の状態までは確定できない。

検証用の Show Chat / Task switch は、非表示にする分岐から既存の表示処理に進める。Morpheの既定選択では無効。Task利用可否、モデルの選択とTask送信にはアプリの既存の判定が引き続き適用される。

| Google APK | 確認範囲 |
| --- | --- |
| 17.54.18.ve、17.72.17.ve、17.76.20.ve、17.78.14.ve、17.78.15.sa、17.80.18.ve、17.80.18.sa | 元のベースAPKに既定パッチと切り替えパッチを適用。切り替え分岐とクローン契約を検証。 |
| 17.70.11.ve | 保存していたパッチ適用済みAPKのマニフェストから元のパッケージ名を復元した検証素材で、切り替えパッチ単体を適用。切り替え分岐を検証。元APKからの一式適用は未確認。 |

Android 17のアカウントなし検証機で、17.78.14.veの候補とGemini 1.0.1009090390がログイン画面に到達した。Task利用可能な同一アカウントで公式・クローンの表示と送信を比較する検証、および報告者環境での再現確認が残っている。

### 次回のGoogle APK更新時

リソース名 assistant_robin_chat_mode_toggle_chat と assistant_robin_chat_mode_toggle_task から切り替えを含むレイアウトを特定する。描画側で同じViewのnull判定とsetVisibility(GONE)を探し、Phenotype 45815656の値を受けるフィールドにつながるか確認する。既存の表示処理への分岐先を特定した後、版別プロファイルにメソッドとフィールドを記録し、Morpheで候補を選択して元APKに適用する。

17.54.18.veの描画コードでは、null以外のViewを持つ場合にフィールド判定へ分岐し、GONEの値は別レジスタから読み込む。17.70.11.ve以降の確認済みAPKでは、nullなら描画をスキップし、描画経路はComposeView.getLayoutParamsから始まる。どちらも既存の分岐先を使う。検証ではフック対象の1命令以外のオペコード、レジスタ総数、命令幅、参照、分岐先が保たれていることを確認する。

検証MPPとログはMacの ~/Documents/GeminiPatch-178018-audit/issue10/live/ に記録。最終MPPに対するログは all8-older.log と all8-newer.log。各版の適用結果は *-all8.json にある。
