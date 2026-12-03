# jar-dep-check (Java / Maven)

Ant ビルドの Java プロジェクト配下にある JAR を収集し、アプリの `.java` ソースから **直接 import されているか** を判定する CLI です。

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
| `--src <dir>` | import 検索のルート（省略時は project root） |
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

## Limitations

- import ベースのみ（リフレクション等は対象外）
- 推移依存の要否までは判定しない
- `rg` 必須

## Development

```bash
mvn test
mvn -q package
```
