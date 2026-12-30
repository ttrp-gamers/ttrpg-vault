package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.map.request.MapObjectItemDto;
import com.ttrp.manager.dto.map.request.MapObjectRequest;
import com.ttrp.manager.entity.User;
import com.ttrp.manager.entity.map.Asset;
import com.ttrp.manager.entity.map.Map;
import com.ttrp.manager.entity.map.MapObject;
import com.ttrp.manager.helper.authentication.UserIdentity;
import com.ttrp.manager.mapper.EntityToDto.AssetsResponseMapper;
import com.ttrp.manager.mapper.EntityToDto.MapObjectMapper;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.repository.map.AssetRepository;
import com.ttrp.manager.repository.map.MapObjectRepository;
import com.ttrp.manager.repository.map.MapRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MapServiceTest {

    @Mock private MapObjectRepository mapObjectRepository;
    @Mock private UserRepository userRepository;
    @Mock private MapRepository mapRepository;
    @Mock private AssetRepository assetRepository;
    @Mock private MapObjectMapper mapObjectMapper;
    @Mock private AssetsResponseMapper assetsResponseMapper;

    @Test
    void saveMapObjectsState_defaultsMissingLockFlagToFalse() {
        User owner = new User();
        owner.setId(2L);
        Map map = new Map();
        map.setId(7L);
        map.setOwner(owner);
        Asset asset = new Asset();
        asset.setId(11L);
        when(mapRepository.findById(7L)).thenReturn(Optional.of(map));
        when(assetRepository.findById(11L)).thenReturn(Optional.of(asset));

        MapService service = new MapService(
                mapObjectRepository,
                userRepository,
                mapRepository,
                assetRepository,
                mapObjectMapper,
                assetsResponseMapper
        );
        MapObjectRequest request = new MapObjectRequest(
                7L,
                List.of(new MapObjectItemDto(11L, 1, 2, null, null, null, null, null))
        );

        when(mapObjectRepository.saveAll(anyList())).thenAnswer(invocation -> {
            List<MapObject> savedObjects = invocation.getArgument(0);
            assertThat(savedObjects).singleElement()
                    .extracting(MapObject::getIsLocked)
                    .isEqualTo(false);
            return savedObjects;
        });

        service.saveMapObjectsState(request, new UserIdentity(2L, "user@example.com", null, List.of()));

        verify(mapObjectRepository).saveAll(anyList());
    }
}
