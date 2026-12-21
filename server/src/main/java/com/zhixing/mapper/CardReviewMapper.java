package com.zhixing.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zhixing.entity.CardReview;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

public interface CardReviewMapper extends BaseMapper<CardReview> {

    @Select("SELECT r.card_id FROM card_review r JOIN card c ON c.id = r.card_id "
            + "WHERE r.user_id = #{userId} AND r.due_date <= #{bizDate} AND c.card_type = #{cardType} AND c.status = 1 "
            + "AND (c.user_id IS NULL OR c.user_id = #{userId}) "
            + "AND r.id = (SELECT MAX(x.id) FROM card_review x WHERE x.user_id = r.user_id AND x.card_id = r.card_id) "
            + "ORDER BY r.due_date ASC, r.id ASC LIMIT #{limit}")
    List<Long> selectDueCardIds(@Param("userId") Long userId, @Param("bizDate") LocalDate bizDate,
                                @Param("cardType") int cardType, @Param("limit") int limit);

    /** 复习欠账：最新一条复习记录已到期、仍未清的卡片数（不分类型） */
    @Select("SELECT COUNT(DISTINCT r.card_id) FROM card_review r JOIN card c ON c.id = r.card_id "
            + "WHERE r.user_id = #{userId} AND r.due_date <= #{bizDate} AND c.status = 1 "
            + "AND (c.user_id IS NULL OR c.user_id = #{userId}) "
            + "AND r.id = (SELECT MAX(x.id) FROM card_review x WHERE x.user_id = r.user_id AND x.card_id = r.card_id)")
    int countDue(@Param("userId") Long userId, @Param("bizDate") LocalDate bizDate);

    @Select("SELECT * FROM card_review WHERE user_id = #{userId} AND card_id = #{cardId} ORDER BY id DESC LIMIT 1")
    CardReview selectLatest(@Param("userId") Long userId, @Param("cardId") Long cardId);

    @Select("SELECT DISTINCT card_id FROM card_review WHERE user_id = #{userId}")
    List<Long> selectLearnedCardIds(@Param("userId") Long userId);
}
