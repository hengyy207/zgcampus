package com.zgcampus.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.zgcampus.entity.LikeRecord;
import com.zgcampus.vo.LikeStatusVO;

/**
 * 点赞服务接口
 * 点赞数据用 Redis Set 缓存（判断是否点过赞 + 统计数量），MySQL 保存点赞记录
 */
public interface LikeService extends IService<LikeRecord> {

    /**
     * 点赞 / 取消点赞（切换）
     *
     * @param postId 帖子ID
     * @return 切换后的点赞状态和数量
     */
    LikeStatusVO toggleLike(Long postId);

    /**
     * 查询某帖子的点赞状态（当前登录用户是否已点赞 + 点赞数量）
     */
    LikeStatusVO getStatus(Long postId);

    /**
     * 判断某用户是否点赞过某帖子
     */
    boolean isLiked(Long userId, Long postId);

    /**
     * 删除某帖子的全部点赞记录，并清除该帖子的点赞集合缓存
     * （帖子被删除时调用，避免 like_record 留下指向已删帖子的脏数据）
     */
    void removeLikesByPost(Long postId);

    /**
     * 清除某帖子的点赞用户集合缓存
     * （点赞关系发生变化时调用，缓存没跟上会导致点赞数不准）
     */
    void evictLikeCache(Long postId);
}
