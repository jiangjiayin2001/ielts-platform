package com.ielts.platform.business.persistence;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * MyBatis has no built-in handler for {@link UUID}, and the schema stores identifiers as
 * {@code CHAR(36)} (V10). This handler binds a UUID as its canonical string form and parses it
 * back on read.
 *
 * <p>It lives in the shared {@code persistence} package because more than one module maps
 * {@code users.id} ({@code mappers/identity/UserMapper.xml}, {@code mappers/admin/AdminStudentMapper.xml}).
 * It is referenced explicitly as {@code typeHandler=...} so no global registration or extra
 * MyBatis configuration key is required.
 */
public class UuidTypeHandler extends BaseTypeHandler<UUID> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, UUID parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setString(i, parameter.toString());
    }

    @Override
    public UUID getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return fromString(rs.getString(columnName));
    }

    @Override
    public UUID getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return fromString(rs.getString(columnIndex));
    }

    @Override
    public UUID getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return fromString(cs.getString(columnIndex));
    }

    private static UUID fromString(String value) {
        return value == null ? null : UUID.fromString(value);
    }
}
