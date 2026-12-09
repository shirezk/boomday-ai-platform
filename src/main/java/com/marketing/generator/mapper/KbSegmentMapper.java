package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.KbSegment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface KbSegmentMapper extends BaseMapper<KbSegment> {

    /**
     * 关键词检索（MySQL FULLTEXT ngram），与向量检索结果做混合排序。
     */
    @Select("SELECT s.*, d.title AS doc_title FROM kb_segments s "
            + "JOIN kb_documents d ON d.id = s.doc_id "
            + "WHERE d.user_id = #{userId} AND d.status = 1 "
            + "AND MATCH(s.content) AGAINST (#{keyword} IN NATURAL LANGUAGE MODE) "
            + "LIMIT #{limit}")
    List<KbSegment> searchByKeyword(@Param("userId") Long userId,
                                    @Param("keyword") String keyword,
                                    @Param("limit") int limit);
}
