package com.vitube.online_learning.mapper;

import com.vitube.online_learning.dto.LessonDTO;
import com.vitube.online_learning.dto.response.LessonResponse;
import com.vitube.online_learning.entity.Lesson;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(componentModel = "spring", uses = {LessonProgressMapper.class})
public interface LessonMapper {

    @Mapping(target = "lessonProgressDTO", ignore = true)
    LessonResponse lessonToLessonResponse(Lesson lesson);



    @Mapping(target = "presignedUrl", ignore = true)
    @Mapping(target = "courseId", ignore = true)
    @Mapping(target = "lessonProgress", ignore = true)
    LessonDTO entityToDto(Lesson lesson);

    @BeanMapping(nullValuePropertyMappingStrategy  = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "lessonKey", ignore = true)
    @Mapping(target = "course", ignore = true)
    void dtoToEntity(LessonDTO lessonDTO, @MappingTarget Lesson lesson);
}
