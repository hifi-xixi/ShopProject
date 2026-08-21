package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.MessageRecord;
import org.apache.ibatis.annotations.Mapper;

/**
 * 本地消息表 Mapper（事务性发件箱）
 */
@Mapper
public interface MessageRecordMapper extends BaseMapper<MessageRecord> {
}
