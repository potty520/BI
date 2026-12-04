package com.rbi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rbi.entity.Favorite;
import com.rbi.entity.Notice;
import com.rbi.entity.Plugin;
import com.rbi.entity.Todo;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface NoticeMapper extends BaseMapper<Notice> {}
