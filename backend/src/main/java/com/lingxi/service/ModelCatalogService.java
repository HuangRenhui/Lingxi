package com.lingxi.service;

import com.lingxi.dto.ModelCatalogSaveRequest;
import com.lingxi.vo.ModelCatalogVO;

import java.util.List;

/**
 * 模型目录服务：管理端主数据维护与用户端上架目录读取。
 */
public interface ModelCatalogService {

    /** 管理端分页列表。 */
    ModelCatalogVO.Paged list(int page, int size, String keyword, String category, Integer enabled);

    /** 管理端汇总统计。 */
    ModelCatalogVO.Stats stats();

    /** 管理端详情。 */
    ModelCatalogVO get(Long id);

    /** 新建模型。 */
    ModelCatalogVO create(ModelCatalogSaveRequest request);

    /** 更新模型。 */
    ModelCatalogVO update(Long id, ModelCatalogSaveRequest request);

    /** 删除模型（逻辑删除）。 */
    void delete(Long id);

    /** 上下架切换。 */
    ModelCatalogVO updateEnabled(Long id, boolean enabled);

    /** 用户端按应用 key 读取已上架模型，按 sort 升序。 */
    List<ModelCatalogVO> listEnabledByApp(String appKey);
}
