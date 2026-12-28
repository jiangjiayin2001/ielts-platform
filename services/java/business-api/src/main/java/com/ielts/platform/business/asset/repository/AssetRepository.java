package com.ielts.platform.business.asset.repository;

import com.ielts.platform.business.asset.domain.AssetRow;

import java.util.List;
import java.util.Optional;

/** Persistence boundary for the {@code assets} table. */
public interface AssetRepository {

    void save(AssetRow row);

    long count(String kind, String pattern);

    List<AssetRow> findPage(String kind, String pattern, int limit, long offset);

    Optional<AssetRow> findById(String assetId);

    Optional<AssetRow> findByStoragePath(String storagePath);

    int deleteById(String assetId);
}
