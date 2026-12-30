package com.johnprice.dispatch.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.johnprice.dispatch.domain.PaymentTransaction;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PaymentTransactionMapper extends BaseMapper<PaymentTransaction> {
}
