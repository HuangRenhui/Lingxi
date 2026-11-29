package com.lingxi.service;

import com.lingxi.dto.RedeemCodeUseRequest;
import com.lingxi.vo.WalletAccountVO;

public interface RedeemCodeUseService {

    /** 核销兑换码并给当前用户入账，返回入账后的钱包账户。 */
    WalletAccountVO use(RedeemCodeUseRequest request);
}
