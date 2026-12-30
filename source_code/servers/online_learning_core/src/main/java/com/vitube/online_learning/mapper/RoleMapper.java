package com.vitube.online_learning.mapper;

import com.vitube.online_learning.dto.RoleDTO;
import com.vitube.online_learning.entity.Role;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface RoleMapper {
    @Mapping(target = "users", ignore = true)
    Role dtoToRole(RoleDTO dto);
    RoleDTO roleToDto(Role role);
}
