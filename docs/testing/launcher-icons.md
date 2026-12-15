# Launcher icon checks

Morphe Manager のパッチ設定からデザインを選択する。初期値は Original。変更時は元 APK にパッチを当て直す。Google のアイコン表示・非表示は従来どおり Gemini 内の設定で切り替える。

| パッチするアプリ | パッチ | 項目 | 対象の mipmap | 元 APK のパス |
| --- | --- | --- | --- | --- |
| Gemini | Gemini launcher icon | Gemini app icon | ic_bard | res/tf.xml |
| Google | Google and Gemini icons | Google app icon | ic_launcher_google_search | res/_FY.xml |
| Google | Google and Gemini icons | Gemini in Recents | assistant_robin_ic_activity | res/0ya.xml |

選択肢は Original、A · Midnight、B · Electric、C · Morphe、E · Mint。CLI では Google 用に `-OgoogleIcon=b`、Gemini 用に `-OgeminiIcon=e` のように小文字で指定する。後者は両 APK に個別指定する。

## 新バージョンを追加するとき

1. `aapt2 dump resources` とマニフェストで上表のエントリー、型、参照先とリソース ID を確認する。難読化されたパスは将来変わる可能性がある。変更時はバージョン別に切り替え、無関係なアイコンを書き換えないこと。
2. 通常の Google パッチではコンパイル済みの XML がコピーされる。Google に「Disable Play Store updates」を併用した場合と Gemini ではデコードした XML を再コンパイルする。両方の経路で確認する。Original では各アイコンの XML が元ファイルとバイト単位で一致することも確認する。
3. 下記でパッチ済み APK の実際の描画を比較する。引数は APK、リソース ID、デザインの繰り返し。APK のインストールやアカウント操作は行わない。API 31 でラベル付きプレビューを生成し、API 37 ではラベルを省きモノクロレイヤーの存在も検証する。
4. 検証用エミュレーターへ同じ署名のペアを上書きし、アプリ一覧と最近使ったアプリを確認する。Google の非表示設定と通常の Google アプリも維持されることを確認する。

```sh
scripts/emulator/test-icons.sh emulator-5652 build/icon-preview.png \
  build/google.apk 0x7f110012 google_b \
  build/google.apk 0x7f110010 gemini_e \
  build/gemini.apk 0x7f100004 gemini_e
```

## 0.3.26-dev.3 のローカル検証

- Google の登録済み 10 版で別々のデザインを指定し、両方の XML を検証した。17.82.19.ve ではデコード経路も確認した。
- Gemini 332、345、361 の元 APK で検証した。361 は単体版でも 4 デザインを確認した。353 は既存のパッチ済み APK で ID と参照先を確認した。元 APK での再パッチは未検証。
- Android 12 と 17 でそれぞれ 29 件を 48px と 160px で比較し、一致した。Google 17.82.19.ve と Gemini 361 をインストールして起動し、アプリ一覧で Google B、Gemini E、履歴で Gemini E を確認した。
- パッチ設定の適用には Morphe CLI を使用した。Manager の選択画面と Galaxy での確認は未実施。
