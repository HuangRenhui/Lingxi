package com.lingxi.service;

import com.lingxi.dto.ReportQuery;
import com.lingxi.vo.ReportOverviewVO;
import com.lingxi.vo.ReportShareVO;
import com.lingxi.vo.ReportTopModelVO;
import com.lingxi.vo.ReportTopUserVO;
import com.lingxi.vo.ReportTrendPointVO;

import java.util.List;

/**
 * 管理端数据报表服务。
 */
public interface ReportService {

    ReportOverviewVO overview(ReportQuery query);

    List<ReportTrendPointVO> trend(ReportQuery query);

    List<ReportTopModelVO> topModels(ReportQuery query);

    List<ReportTopUserVO> topUsers(ReportQuery query);

    List<ReportShareVO> distribution(ReportQuery query);
}
