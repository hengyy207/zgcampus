package com.zgcampus.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.zgcampus.common.BusinessException;
import com.zgcampus.common.PageResult;
import com.zgcampus.common.ResultCode;
import com.zgcampus.dto.CommentCreateDTO;
import com.zgcampus.dto.CommentQueryDTO;
import com.zgcampus.dto.PageQueryDTO;
import com.zgcampus.entity.Comment;
import com.zgcampus.entity.Post;
import com.zgcampus.entity.User;
import com.zgcampus.mapper.CommentMapper;
import com.zgcampus.mapper.PostMapper;
import com.zgcampus.mapper.UserMapper;
import com.zgcampus.security.SecurityUtils;
import com.zgcampus.service.CommentService;
import com.zgcampus.vo.CommentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 评论服务实现类
 */
@Service
@RequiredArgsConstructor
public class CommentServiceImpl extends ServiceImpl<CommentMapper, Comment> implements CommentService {

    private final PostMapper postMapper;
    private final UserMapper userMapper;

    @Override
    public void addComment(CommentCreateDTO dto) {
        // 校验帖子是否存在
        Post post = postMapper.selectById(dto.getPostId());
        if (post == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "帖子不存在");
        }
        // 组装评论对象（评论者 = 当前登录用户）
        Comment comment = new Comment();
        comment.setUserId(SecurityUtils.getUserId());
        comment.setPostId(dto.getPostId());
        comment.setContent(dto.getContent());
        comment.setCreateTime(LocalDateTime.now());
        baseMapper.insert(comment);
        // 注意：这里不再清帖子详情缓存。
        // 评论已经不进详情缓存了（详情只存 commentCount 这个数字，且每次读缓存时都会用
        // 数据库最新值刷新），所以发评论不会让缓存变脏，也就没必要把整份详情缓存打掉。
    }

    @Override
    public PageResult<CommentVO> pageCommentsByPostId(CommentQueryDTO dto) {
        if (dto.getPostId() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "帖子ID不能为空");
        }
        // 排序：时间倒序（最新评论在最前），让用户发完评论立刻能在第一页看到自己
        // 关键细节：只按 create_time 排序时，若多条评论时间完全相同（同一秒插入），
        // MySQL 的排序结果是不稳定的 —— 分页时会出现"同一条评论在两页重复出现，
        // 另一条却怎么也翻不到"。追加 id 倒序作为兜底排序字段即可彻底避免。
        Page<Comment> page = baseMapper.selectPage(new Page<>(dto.getPage(), dto.getSize()),
                new LambdaQueryWrapper<Comment>()
                        .eq(Comment::getPostId, dto.getPostId())
                        .orderByDesc(Comment::getCreateTime)
                        .orderByDesc(Comment::getId));
        // 详情页不需要"所属帖子标题"（本身就站在这个帖子里），省一次帖子查询
        return PageResult.of(convertToVOList(page.getRecords(), false),
                page.getTotal(), dto.getPage(), dto.getSize());
    }

    @Override
    public void deleteComment(Long id) {
        Comment comment = baseMapper.selectById(id);
        if (comment == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "评论不存在");
        }
        // 权限判断：本人 或 管理员 才能删除
        Long currentUserId = SecurityUtils.getUserId();
        boolean isOwner = comment.getUserId().equals(currentUserId);
        if (!isOwner && !SecurityUtils.isAdmin()) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "只能删除自己的评论");
        }
        baseMapper.deleteById(id);
        // 同 addComment：评论不在详情缓存里，无需清缓存
    }

    @Override
    public PageResult<CommentVO> pageMyComments(PageQueryDTO dto) {
        // 数据权限：只看自己的评论
        Long currentUserId = SecurityUtils.getUserId();
        Page<Comment> page = baseMapper.selectPage(new Page<>(dto.getPage(), dto.getSize()),
                new LambdaQueryWrapper<Comment>()
                        .eq(Comment::getUserId, currentUserId)
                        .orderByDesc(Comment::getCreateTime)
                        // 理由同上：加 id 兜底，避免同秒评论导致分页错乱
                        .orderByDesc(Comment::getId));
        // "我的评论"要显示评论出自哪篇帖子，所以带上帖子标题
        return PageResult.of(convertToVOList(page.getRecords(), true),
                page.getTotal(), dto.getPage(), dto.getSize());
    }

    /**
     * 批量把 Comment 转成 CommentVO
     *
     * @param comments 评论列表
     * @param withPost 是否附带所属帖子ID与标题（"我的评论"列表需要，帖子详情页不需要）
     */
    private List<CommentVO> convertToVOList(List<Comment> comments, boolean withPost) {
        if (comments == null || comments.isEmpty()) {
            return Collections.emptyList();
        }
        // 批量查评论者信息，避免 N+1 查询
        List<Long> userIds = comments.stream()
                .map(Comment::getUserId).distinct().collect(Collectors.toList());
        Map<Long, User> userMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        // 需要帖子标题时，再批量查一次帖子
        Map<Long, Post> postMap = withPost
                ? postMapper.selectBatchIds(comments.stream()
                        .map(Comment::getPostId).distinct().collect(Collectors.toList())).stream()
                        .collect(Collectors.toMap(Post::getId, Function.identity()))
                : Collections.emptyMap();

        return comments.stream().map(comment -> {
            CommentVO vo = new CommentVO();
            vo.setId(comment.getId());
            vo.setContent(comment.getContent());
            vo.setUserId(comment.getUserId());
            vo.setPostId(comment.getPostId());
            vo.setCreateTime(comment.getCreateTime());
            User user = userMap.get(comment.getUserId());
            vo.setUsername(user != null ? user.getUsername() : "未知用户");
            vo.setAvatar(user != null ? user.getAvatar() : "");
            if (withPost) {
                // 帖子被删除时 selectBatchIds 查不到（@TableLogic 会自动过滤），给个占位文案
                Post post = postMap.get(comment.getPostId());
                vo.setPostTitle(post != null ? post.getTitle() : "帖子已删除");
            }
            return vo;
        }).collect(Collectors.toList());
    }
}