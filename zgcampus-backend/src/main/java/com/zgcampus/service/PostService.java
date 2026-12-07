package com.zgcampus.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.zgcampus.common.PageResult;
import com.zgcampus.dto.PostCreateDTO;
import com.zgcampus.dto.PostQueryDTO;
import com.zgcampus.dto.PostUpdateDTO;
import com.zgcampus.entity.Post;
import com.zgcampus.vo.PostDetailVO;
import com.zgcampus.vo.PostVO;

import java.util.List;

/**
 * 帖子服务接口
 */
public interface PostService extends IService<Post> {

    /**
     * 发布帖子
     */
    void createPost(PostCreateDTO dto);

    /**
     * 分页查询帖子列表（支持分类过滤、关键字搜索）
     * 注意：只返回"正常"状态的帖子，待审核/已驳回的不对外展示
     */
    PageResult<PostVO> pagePosts(PostQueryDTO dto);

    /**
     * 后台分页查询帖子（不过滤审核状态，管理员需要看到待审核的内容）
     */
    PageResult<PostVO> pagePostsForAdmin(PostQueryDTO dto);

    /**
     * 查询帖子详情（含评论），并统计浏览量
     */
    PostDetailVO getDetail(Long id);

    /**
     * 删除帖子：普通用户只能删自己的，管理员可以删所有
     */
    void deletePost(Long id);

    void updatePost(Long id, PostUpdateDTO dto);

    /**
     * 分页查询当前用户的帖子
     */
    PageResult<PostVO> pageMyPosts(PostQueryDTO dto);

    /**
     * 热榜：按热度（点赞×3 + 浏览×1）取前 N 篇帖子
     */
    List<PostVO> listHotPosts(int limit);
    /**
     * 清除帖子详情缓存（评论变化、点赞变化、删除帖子时调用）
     */
    void evictDetailCache(Long postId);

    // ==================== 内容治理（审核状态机） ====================

    /**
     * 转入待审核：正常（0）→ 待审核（1）
     * 由举报数达到阈值的场景调用。只做状态迁移和缓存失效，
     * 不做删除——审核动作必须是可逆的，误判了还能放回来
     */
    void markPending(Long postId);

    /**
     * 恢复为正常：待审核（1）→ 正常（0）
     * 举报全部被驳回时调用。已驳回（2）的帖子不会因为这个方法被放出来
     */
    void restoreFromPending(Long postId);

    /**
     * 按违规移除：管理员判定举报成立后调用
     * 与 deletePost 的区别是没有"本人或管理员"的权限校验（调用方已完成鉴权），
     * 并且会把状态标记为"已驳回"留痕
     */
    void removeByModeration(Long postId);
}
