package com.lingxi.service;

import com.lingxi.vo.ReportOverviewVO;
import com.lingxi.vo.ReportShareVO;
import com.lingxi.vo.ReportTopModelVO;
import com.lingxi.vo.ReportTopUserVO;
import com.lingxi.vo.ReportTrendPointVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 管理端数据报表服务。
 */
public interface ReportService {

    ReportOverviewVO overview(LocalDate startDate, LocalDate endDate);

    List<ReportTrendPointVO> trend(LocalDate startDate, LocalDate endDate, String granularity);

    List<ReportTopModelVO> topModels(LocalDate startDate, LocalDate endDate, Integer limit);

    List<ReportTopUserVO> topUsers(LocalDate startDate, LocalDate endDate, Integer limit);

    List<ReportShareVO> distribution(LocalDate startDate, LocalDate endDate, String dimension);
}
