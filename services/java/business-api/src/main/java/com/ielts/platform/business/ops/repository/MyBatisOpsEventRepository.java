package com.ielts.platform.business.ops.repository;

import com.ielts.platform.business.ops.domain.OpsEventInsertRow;
import com.ielts.platform.business.ops.mapper.OpsEventMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Thin MyBatis implementation of {@link OpsEventRepository}; SQL lives in
 * {@code mappers/ops/OpsEventMapper.xml}. Every event is appended in its own short transaction
 * so an insert never joins or holds the caller's business transaction.
 */
@Repository
public class MyBatisOpsEventRepository implements OpsEventRepository {

    private final OpsEventMapper mapper;

    public MyBatisOpsEventRepository(OpsEventMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public void append(OpsEventInsertRow row) {
        mapper.insert(row);
    }
}
