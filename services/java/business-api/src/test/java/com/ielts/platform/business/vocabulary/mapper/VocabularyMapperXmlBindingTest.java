package com.ielts.platform.business.vocabulary.mapper;

import com.ielts.platform.business.persistence.UuidTypeHandler;
import com.ielts.platform.business.vocabulary.domain.VocabularyCustomBookWordRow;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.mapping.ResultMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guard for {@code classpath:mappers/vocabulary/VocabularyMapper.xml}（T71 自建词书部分）。
 *
 * <p>线上踩过的坑固化在这里：{@code selectCustomBookWords} 若用 {@code resultType} 自动映射，
 * MyBatis 会把 {@code CHAR(36)} 列取成 String，再去匹配构造器里的 {@code UUID} 参数，
 * 运行期抛 {@code argument type mismatch} → 500。所以这里断言它必须走显式
 * constructor resultMap，且 {@code word_id} 绑定 {@link UuidTypeHandler}。
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.datasource.password=test-only-password",
                "spring.data.redis.password=test-only-password",
                "app.redis.monitor.enabled=false",
                "app.writing.worker.enabled=false",
                "spring.config.import=optional:configtree:/run/secrets/"
        }
)
class VocabularyMapperXmlBindingTest {

    private static final String NAMESPACE = "com.ielts.platform.business.vocabulary.mapper.VocabularyMapper";
    private static final String MAPPER_XML = "mappers/vocabulary/VocabularyMapper.xml";

    @Autowired
    private SqlSessionFactory sqlSessionFactory;

    @Test
    void customBookStatementsAreRegisteredWithExpectedCommandTypes() {
        Configuration configuration = sqlSessionFactory.getConfiguration();

        assertStatement(configuration, "selectBookById", SqlCommandType.SELECT);
        assertStatement(configuration, "insertCustomBook", SqlCommandType.INSERT);
        assertStatement(configuration, "countOwnedBooks", SqlCommandType.SELECT);
        assertStatement(configuration, "countOwnedBookName", SqlCommandType.SELECT);
        assertStatement(configuration, "selectNextBookSortOrder", SqlCommandType.SELECT);
        assertStatement(configuration, "updateCustomBook", SqlCommandType.UPDATE);
        assertStatement(configuration, "deleteSettingsForBook", SqlCommandType.DELETE);
        assertStatement(configuration, "deleteCustomBook", SqlCommandType.DELETE);
        assertStatement(configuration, "insertBookWord", SqlCommandType.INSERT);
        assertStatement(configuration, "deleteBookWord", SqlCommandType.DELETE);
        assertStatement(configuration, "countWordsInBook", SqlCommandType.SELECT);
        assertStatement(configuration, "selectMaxBookWordSeq", SqlCommandType.SELECT);
        assertStatement(configuration, "selectExistingWordIds", SqlCommandType.SELECT);
        assertStatement(configuration, "selectCustomBookWords", SqlCommandType.SELECT);
    }

    @Test
    void customBookWordQueryMapsUuidColumnThroughConstructorResultMap() {
        MappedStatement statement =
                sqlSessionFactory.getConfiguration().getMappedStatement(NAMESPACE + ".selectCustomBookWords");

        List<ResultMap> resultMaps = statement.getResultMaps();
        assertThat(resultMaps).hasSize(1);
        ResultMap resultMap = resultMaps.get(0);
        assertThat(resultMap.getType()).isEqualTo(VocabularyCustomBookWordRow.class);

        List<ResultMapping> constructorMappings = resultMap.getConstructorResultMappings();
        assertThat(constructorMappings).hasSize(4);

        ResultMapping wordId = constructorMappings.get(0);
        assertThat(wordId.getColumn()).isEqualTo("word_id");
        assertThat(wordId.getJavaType()).isEqualTo(UUID.class);
        assertThat(wordId.getTypeHandler()).isInstanceOf(UuidTypeHandler.class);
    }

    @Test
    void mapperXmlUsesNoDollarBraceSubstitution() throws IOException {
        try (InputStream in = new ClassPathResource(MAPPER_XML).getInputStream()) {
            String xml = StreamUtils.copyToString(in, StandardCharsets.UTF_8);
            assertThat(xml).doesNotContain("${");
        }
    }

    private static void assertStatement(Configuration configuration, String id, SqlCommandType expected) {
        String fullId = NAMESPACE + "." + id;
        assertThat(configuration.hasStatement(fullId)).as(fullId).isTrue();
        assertThat(configuration.getMappedStatement(fullId).getSqlCommandType()).isEqualTo(expected);
    }
}
