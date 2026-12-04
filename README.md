# jar-dep-check (Java / Maven)

Ant ビルドの Java プロジェクト配下にある JAR を収集し、アプリの `.java` の **import** および `.xml` 内の **FQCN 風参照**（Spring Batch / Seam の `class="..."` など）から直接使われているかを判定する CLI です。

Python 版 (`jar-dependency-checker`) と同等の機能を Java Maven で実装しています。ソース検索には [ripgrep](https://github.com/BurntSushi/ripgrep) (`rg`) を使います。

## Requirements

- JDK 17+
- Maven 3.9+
- `rg` (ripgrep) が PATH 上にあること

## Build

```bash
mvn -q package
# -> target/jar-dep-check-0.1.0.jar （shaded / 実行可能）
```

## Usage

```bash
java -jar target/jar-dep-check-0.1.0.jar <project-root>
java -jar target/jar-dep-check-0.1.0.jar <project-root> --format tsv-jar
java -jar target/jar-dep-check-0.1.0.jar <project-root> --format tsv-file --max-files 5
java -jar target/jar-dep-check-0.1.0.jar <project-root> --jar lib/acme.jar --format tsv-jar
```

### Options

| Option | Description |
|--------|-------------|
| `--config <path>` | 除外設定ファイル（省略時は `<project-root>/.jar-dep-ignore`） |
| `--src <dir>` | `.java` / `.xml` 検索のルート（省略時は project root） |
| `--format text\|json\|tsv-file\|tsv-jar` | 出力形式（デフォルト: `text`） |
| `--max-files N` | JAR あたりのヒットファイル上限。`0`=全件（デフォルト） |
| `--jar <path>` | 調査対象 JAR を指定（繰り返し可）。ファイル名のみ（例: `acme.jar`）なら同名をすべて対象。ディレクトリ付きパスはカレントディレクトリ基準 |

### Sample project

Python 版のサンプルを流用できます。

```bash
java -jar target/jar-dep-check-0.1.0.jar ../jar-dependency-checker/examples/sample-ant-project --format tsv-jar
```

## Exclude config (`.jar-dep-ignore`)

gitignore 互換（JGit IgnoreNode）。デフォルト除外: `.git/`, `build/`, `dist/`, `out/`, `bin/`, `target/`

## How it works

1. プロジェクト配下の `*.jar` を再帰収集（除外ルール適用）
2. 各 JAR 内の `.class` からトップレベルクラス（FQCN）を抽出
3. `rg` で `.java` の `import` 行と、`.xml` 内の FQCN 風文字列を収集
4. **クラス単位**で突合し、USED / UNUSED を報告（`import pkg.*` のみそのパッケージに属するクラスがあればヒット）

## Limitations

- リフレクションや `Class.forName`、`.properties` などは検出しません
- XML はパーサではなく文字列スキャンです（URL は除外、誤検知・漏れの余地あり）
- 同一クラスを複数 JAR が持つ場合、いずれも USED になり得ます
- `import pkg.*` はパッケージ内のいずれかのクラスがあれば USED（クラスまでは特定しない）
- 推移依存が実行時に必要かどうかまでは判定しません
- `rg` が必須です

## Development

```bash
mvn test
mvn -q package
```
