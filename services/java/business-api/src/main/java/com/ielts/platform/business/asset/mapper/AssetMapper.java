package com.ielts.platform.business.asset.mapper;

import com.ielts.platform.business.asset.domain.AssetRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * Native MyBatis mapper for the {@code assets} table. All SQL lives in
 * {@code classpath:mappers/asset/AssetMapper.xml}.
 */
@Mapper
public interface AssetMapper {

    void insert(@Param("row") AssetRow row);

    long countAssets(
            @Param("kind") String kind,
            @Param("pattern") String pattern
    );

    List<AssetRow> selectAssets(
            @Param("kind") String kind,
            @Param("pattern") String pattern,
            @Param("limit") int limit,
            @Param("offset") long offset
    );

    AssetRow selectById(@Param("assetId") String assetId);

    AssetRow selectByStoragePath(@Param("storagePath") String storagePath);

    int deleteById(@Param("assetId") String assetId);
}
