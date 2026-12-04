# jar-dep-check (Java / Maven)

Ant ビルドの Java プロジェクト配下にある JAR を収集し、アプリの `.java` の **import** および `.xml` 内の **FQCN 風参照**（Spring Batch / Seam の `class="..."` など）から直接使われているかを判定する CLI です。

Python 版 (`jar-dependency-checker`) と同等の機能を Java Maven で実装しています。ソース検索には [ripgrep](https://github.com/BurntSushi/ripgrep) (`rg`) を使います。

## Requirements

- JDK 17+
- Maven 3.9+
- `rg` (ripgrep) が PATH 上にあること（依存チェック時）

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

## GAV command

JAR 内の `META-INF/maven/**/pom.properties` から Maven 座標（GAV）を読み取り、あわせて **JAR ファイル全体の SHA-1**（小文字 hex）を出力します（オフライン）。依存チェックとは別サブコマンドです。`rg` は不要です。

SHA-1 は Maven Central の checksum 検索（例: `central.sonatype.com/solrsearch/select?q=1:"<sha1>"`）に使えます。

```bash
java -jar target/jar-dep-check-0.1.0.jar gav <project-root>
java -jar target/jar-dep-check-0.1.0.jar gav <project-root> --format tsv
java -jar target/jar-dep-check-0.1.0.jar gav <project-root> --format json --jar acme.jar
```

| Option | Description |
|--------|-------------|
| `--config <path>` | 除外設定（省略時は `<project-root>/.jar-dep-ignore`） |
| `--format text\|json\|tsv` | 出力形式（デフォルト: `text`） |
| `--jar <path>` | 対象 JAR 指定（依存チェックと同じ規則） |

TSV 列: `jar_file`, `jar_dir`, `sha1`, `groupId`, `artifactId`, `version`, `error`  
（1 JAR に複数の `pom.properties` がある場合は GAV ごと 1 行。`sha1` は同じ値が繰り返されます）

## Exclude config (`.jar-dep-ignore`)

gitignore 互換（JGit IgnoreNode）。デフォルト除外: `.git/`, `build/`, `dist/`, `out/`, `bin/`, `target/`

## How it works

1. プロジェクト配下の `*.jar` を再帰収集（除外ルール適用）
2. 各 JAR 内の `.class` からパッケージ名を抽出
3. `rg` で `.java` の `import` 行と、`.xml` 内の FQCN 風文字列を収集
4. パッケージをセグメント境界で突合し、USED / UNUSED を報告

## Limitations

- リフレクションや `Class.forName`、`.properties` などは検出しません
- XML はパーサではなく文字列スキャンです（URL は除外、誤検知・漏れの余地あり）
- GAV は JAR 埋め込みの `pom.properties` のみ（Maven Central 検索・ファイル名推測なし）
- 同一パッケージを複数 JAR が持つ場合、いずれも USED になり得ます
- 推移依存が実行時に必要かどうかまでは判定しません
- 依存チェックには `rg` が必須です

## Development

```bash
mvn test
mvn -q package
```
