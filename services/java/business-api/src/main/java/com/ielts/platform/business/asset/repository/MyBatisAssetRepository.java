package com.ielts.platform.business.asset.repository;

import com.ielts.platform.business.asset.domain.AssetRow;
import com.ielts.platform.business.asset.mapper.AssetMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Thin MyBatis implementation of {@link AssetRepository}; all SQL lives in
 * {@code mappers/asset/AssetMapper.xml}.
 */
@Repository
public class MyBatisAssetRepository implements AssetRepository {

    private final AssetMapper mapper;

    public MyBatisAssetRepository(AssetMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void save(AssetRow row) {
        mapper.insert(row);
    }

    @Override
    public long count(String kind, String pattern) {
        return mapper.countAssets(kind, pattern);
    }

    @Override
    public List<AssetRow> findPage(String kind, String pattern, int limit, long offset) {
        return mapper.selectAssets(kind, pattern, limit, offset);
    }

    @Override
    public Optional<AssetRow> findById(String assetId) {
        return Optional.ofNullable(mapper.selectById(assetId));
    }

    @Override
    public Optional<AssetRow> findByStoragePath(String storagePath) {
        return Optional.ofNullable(mapper.selectByStoragePath(storagePath));
    }

    @Override
    public int deleteById(String assetId) {
        return mapper.deleteById(assetId);
    }
}
