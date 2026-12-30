package com.vitube.online_learning.dto.response;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class StatisticResponse {
    @Builder.Default
    private BigDecimal totalIncome = BigDecimal.ZERO;
    @Builder.Default
    private long totalRegistrations = 0;
    @Builder.Default
    private int totalCourses = 0;
    private List<CourseStatsResponse> courseStats;
}
