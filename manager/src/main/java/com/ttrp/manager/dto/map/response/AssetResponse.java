package com.ttrp.manager.dto.map.response;

import com.ttrp.manager.entity.map.ObjectCategory;

public record AssetResponse(
        Long id,
        String name,
        String assetPath,
        ObjectCategory objectCategory
) {
}
