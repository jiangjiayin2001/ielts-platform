package com.ielts.platform.business.admin.mapper;

import com.ielts.platform.business.admin.domain.StudentStatus;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Maps {@code users.status} to {@link StudentStatus} through
 * {@link StudentStatus#fromDatabase(String)} / {@link StudentStatus#toDatabase()}, so the
 * defensive legacy-value handling ({@code DISABLED} → {@code SUSPENDED}) survives the move from
 * JDBC to MyBatis instead of being re-implemented by MyBatis' strict enum name matching.
 */
public class StudentStatusTypeHandler extends BaseTypeHandler<StudentStatus> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, StudentStatus parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setString(i, parameter.toDatabase());
    }

    @Override
    public StudentStatus getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return fromDatabase(rs.getString(columnName));
    }

    @Override
    public StudentStatus getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return fromDatabase(rs.getString(columnIndex));
    }

    @Override
    public StudentStatus getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return fromDatabase(cs.getString(columnIndex));
    }

    private static StudentStatus fromDatabase(String value) {
        return value == null ? null : StudentStatus.fromDatabase(value);
    }
}
