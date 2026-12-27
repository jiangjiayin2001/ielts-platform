# 第三方数据与开源许可说明（THIRD PARTY NOTICES）

本项目的雅思词汇词库在构建与数据迁移阶段引用了以下开源数据。发布或分发本产品时，请保留本文件及对应署名。

## 1. ECDICT 开源词典

- 用途：雅思词书（学术版、基础段、提升段、冲刺段）的单词、音标、中文释义、英文释义与词性基础数据。
- 许可：MIT License
- 项目地址：https://github.com/skywind3000/ECDICT
- 说明：部分词条在此基础上做了筛选、分书与字段清洗。

## 2. Word Atlas（词光）

- 用途：为雅思词书中的单词补充英文例句、例句中文翻译与常用搭配（迁移脚本 `V34__enrich_vocabulary_examples_from_word_atlas.sql`）。
- 数据许可：Creative Commons Attribution 4.0 International（CC BY 4.0）
- 代码许可：MIT License
- 项目地址：https://github.com/designfuchen/word-atlas
- 数据文件：`data/word-atlas.csv`
- 署名（CC BY 4.0 要求）：**Word Atlas contributors**
- 说明：仅使用其中的例句、例句中文翻译与搭配字段，按本站词表匹配后填充，未改动原始数据的含义；原有手写精讲词条不做覆盖。

CC BY 4.0 许可全文：https://creativecommons.org/licenses/by/4.0/legalcode

## 3. 发音音频

- 单词发音默认使用在线词典公开语音接口（有道词典语音）或词库自带音频；如后续替换为其他音源，须在此补充说明。