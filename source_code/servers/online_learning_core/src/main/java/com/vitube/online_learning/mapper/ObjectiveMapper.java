package com.vitube.online_learning.mapper;

import com.vitube.online_learning.dto.ObjectiveDTO;
import com.vitube.online_learning.entity.Objective;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;


@Mapper(componentModel = "spring")
public interface ObjectiveMapper {

    ObjectiveDTO toDto(Objective objective);

    @Mapping(target = "course", ignore = true)
    Objective toEntity(ObjectiveDTO dto);

}
