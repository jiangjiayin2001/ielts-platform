-- V29: 给内置词库补上「常用搭配」。
-- 生词本和背单词页都会展示 collocation；V27 新增该列时全部为 NULL，
-- 导致界面上的搭配一行永远是空的。这里按单词补齐常见搭配（只覆盖内置的 60 个词，
-- 用户自己导入的词不动；已有值也不覆盖，避免冲掉后台维护的内容）。

UPDATE vocab_words SET collocation = 'academic performance'
WHERE word = 'academic' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'access to'
WHERE word = 'access' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'student accommodation'
WHERE word = 'accommodation' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'artificial intelligence'
WHERE word = 'artificial' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'assess the impact'
WHERE word = 'assess' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'automate the process'
WHERE word = 'automate' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'benefit from'
WHERE word = 'benefit' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'biodiversity loss'
WHERE word = 'biodiversity' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'climate change'
WHERE word = 'climate' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'local community'
WHERE word = 'community' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'compulsory education'
WHERE word = 'compulsory' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'improve concentration'
WHERE word = 'concentration' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'traffic congestion'
WHERE word = 'congestion' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'wildlife conservation'
WHERE word = 'conservation' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'consumer behaviour'
WHERE word = 'consumer' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'cultural heritage'
WHERE word = 'cultural' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'school curriculum'
WHERE word = 'curriculum' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'mobile device'
WHERE word = 'device' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'digital technology'
WHERE word = 'digital' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'local economy'
WHERE word = 'economy' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'higher education'
WHERE word = 'education' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'highly efficient'
WHERE word = 'efficient' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'full-time employment'
WHERE word = 'employment' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'natural environment'
WHERE word = 'environment' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'epidemic outbreak'
WHERE word = 'epidemic' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'strong evidence'
WHERE word = 'evidence' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'mental health'
WHERE word = 'health' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'immune system'
WHERE word = 'immune' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'income inequality'
WHERE word = 'inequality' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'transport infrastructure'
WHERE word = 'infrastructure' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'technological innovation'
WHERE word = 'innovation' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'digital literacy'
WHERE word = 'literacy' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'mass migration'
WHERE word = 'migration' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'motivate students'
WHERE word = 'motivate' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'social network'
WHERE word = 'network' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'good nutrition'
WHERE word = 'nutrition' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'childhood obesity'
WHERE word = 'obesity' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'air pollution'
WHERE word = 'pollution' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'poverty line'
WHERE word = 'poverty' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'crime prevention'
WHERE word = 'prevention' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'psychological stress'
WHERE word = 'psychological' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'renewable energy'
WHERE word = 'renewable' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'conduct research'
WHERE word = 'research' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'natural resources'
WHERE word = 'resource' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'tax revenue'
WHERE word = 'revenue' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'apply for a scholarship'
WHERE word = 'scholarship' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'sedentary lifestyle'
WHERE word = 'sedentary' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'significant improvement'
WHERE word = 'significant' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'modern society'
WHERE word = 'society' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'sustainable development'
WHERE word = 'sustainable' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'show symptoms'
WHERE word = 'symptom' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'information technology'
WHERE word = 'technology' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'physical therapy'
WHERE word = 'therapy' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'mass tourism'
WHERE word = 'tourism' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'cultural tradition'
WHERE word = 'tradition' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'public transport'
WHERE word = 'transport' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'rapid urbanization'
WHERE word = 'urbanization' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'vocational training'
WHERE word = 'vocational' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'volunteer work'
WHERE word = 'volunteer' AND (collocation IS NULL OR collocation = '');

UPDATE vocab_words SET collocation = 'social welfare'
WHERE word = 'welfare' AND (collocation IS NULL OR collocation = '');
