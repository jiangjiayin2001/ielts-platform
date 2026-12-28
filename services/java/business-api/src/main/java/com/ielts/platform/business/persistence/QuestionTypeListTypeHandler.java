package com.ielts.platform.business.persistence;

import com.ielts.platform.business.practice.domain.QuestionType;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Maps a comma-separated {@code GROUP_CONCAT(DISTINCT q.type ...)} column to
 * {@code List<QuestionType>} for {@code QuestionSetRow.questionTypes}. Blank / NULL becomes an
 * empty list so a set without questions never fails mapping.
 */
public class QuestionTypeListTypeHandler extends BaseTypeHandler<List<QuestionType>> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, List<QuestionType> parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setString(i, join(parameter));
    }

    @Override
    public List<QuestionType> getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return parse(rs.getString(columnName));
    }

    @Override
    public List<QuestionType> getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return parse(rs.getString(columnIndex));
    }

    @Override
    public List<QuestionType> getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return parse(cs.getString(columnIndex));
    }

    private static List<QuestionType> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<QuestionType> types = new ArrayList<>();
        for (String part : raw.split(",")) {
            String value = part.strip();
            if (!value.isEmpty()) {
                types.add(QuestionType.valueOf(value));
            }
        }
        return List.copyOf(types);
    }

    private static String join(List<QuestionType> types) {
        if (types == null || types.isEmpty()) {
            return "";
        }
        return types.stream().map(Enum::name).reduce((a, b) -> a + "," + b).orElse("");
    }
}
