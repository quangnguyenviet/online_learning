package com.vitube.online_learning.mapper;

import com.vitube.online_learning.dto.response.RequireResponse;
import com.vitube.online_learning.entity.Require;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface RequireMapper {

    @Mapping(target = "courseId", ignore = true)
    RequireResponse requireToRequireResponse(Require require);

    @Mapping(target = "course", ignore = true)
    Require responseToRequire(RequireResponse response);
}
