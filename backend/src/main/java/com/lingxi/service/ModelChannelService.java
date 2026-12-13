package com.lingxi.service;

import com.lingxi.dto.ModelChannelCreateRequest;
import com.lingxi.dto.ModelChannelUpdateRequest;
import com.lingxi.entity.ModelChannel;
import com.lingxi.vo.ModelChannelVO;
import com.lingxi.vo.ModelOptionVO;
import com.lingxi.vo.PageResult;

import java.util.List;

/**
 * 模型渠道配置服务。
 */
public interface ModelChannelService {

    PageResult<ModelChannelVO> list(int page, int size, String keyword, Integer enabled);

    ModelChannelVO get(Long id);

    ModelChannelVO create(ModelChannelCreateRequest request);

    ModelChannelVO update(Long id, ModelChannelUpdateRequest request);

    void delete(Long id);

    /** 管理端渠道运营指标：今日调用数、成功调用平均延迟与成功率。 */
    List<ModelChannelVO.Stats> stats();

    /** 用户端可见的可用模型列表。 */
    List<ModelOptionVO> listAvailableModels();

    /** 按权重从健康渠道中选出一条；没有可用渠道时抛业务异常。 */
    ModelChannel resolveChannel(String model);
}
