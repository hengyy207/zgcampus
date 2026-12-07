package com.zgcampus.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.zgcampus.common.BusinessException;
import com.zgcampus.common.PageResult;
import com.zgcampus.common.ResultCode;
import com.zgcampus.dto.AdminUserQueryDTO;
import com.zgcampus.dto.LoginDTO;
import com.zgcampus.dto.RegisterDTO;
import com.zgcampus.dto.UserUpdateDTO;
import com.zgcampus.entity.Comment;
import com.zgcampus.entity.LikeRecord;
import com.zgcampus.entity.Post;
import com.zgcampus.entity.User;
import com.zgcampus.mapper.CommentMapper;
import com.zgcampus.mapper.LikeRecordMapper;
import com.zgcampus.mapper.PostMapper;
import com.zgcampus.mapper.UserMapper;
import com.zgcampus.security.JwtUtils;
import com.zgcampus.security.SecurityUtils;
import com.zgcampus.service.AuthTokenService;
import com.zgcampus.service.LikeService;
import com.zgcampus.service.PostService;
import com.zgcampus.service.UserService;
import com.zgcampus.vo.LoginVO;
import com.zgcampus.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 用户服务实现类
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final PostMapper postMapper;
    private final CommentMapper commentMapper;
    private final LikeRecordMapper likeRecordMapper;
    // 清帖子详情缓存、清点赞集合缓存都交给对应 Service，本类不额外依赖 Redis
    private final PostService postService;
    private final LikeService likeService;
    /** 登录白名单：登录时登记 jti，登出/踢人时移除 */
    private final AuthTokenService authTokenService;

    @Override
    public void register(RegisterDTO dto) {
        // 1. 校验用户名是否已存在
        Long count = baseMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, dto.getUsername()));
        if (count > 0) {
            throw new BusinessException("用户名已存在");
        }
        // 2. 构建用户对象，密码用 BCrypt 加密后保存
        User user = new User();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setAvatar("");
        user.setGender(0);
        user.setRole("USER");
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());
        // 3. 保存到数据库
        baseMapper.insert(user);
    }

    @Override
    public LoginVO login(LoginDTO dto) {
        // 1. 按用户名查询用户
        User user = baseMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, dto.getUsername()));
        if (user == null) {
            throw new BusinessException("用户名不存在");
        }
        // 2. 校验密码（BCrypt 匹配）
        if (!passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new BusinessException("密码错误");
        }
        // 3. 签发 JWT Token，后续请求携带即可证明身份
        JwtUtils.IssuedToken issued = jwtUtils.issue(user.getId());
        // 4. 登记到白名单：从这一刻起，这个 Token 才"可被撤销"
        //    （不登记的话，过滤器会认为它不在白名单里，直接当作未登录）
        authTokenService.register(user.getId(), issued.jti());
        // 5. 组装返回
        LoginVO vo = new LoginVO();
        vo.setToken(issued.token());
        vo.setUser(toUserVO(user));
        return vo;
    }

    @Override
    public UserVO getCurrentUserInfo() {
        User user = SecurityUtils.getCurrentUser();
        return toUserVO(user);
    }

    @Override
    public void updateCurrentUser(UserUpdateDTO dto) {
        Long userId = SecurityUtils.getUserId();
        User user = new User();
        user.setId(userId);
        if (StringUtils.hasText(dto.getAvatar())) {
            user.setAvatar(dto.getAvatar());
        }
        if (dto.getGender() != null) {
            // 性别只允许 0/1/2
            if (dto.getGender() < 0 || dto.getGender() > 2) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "性别值不合法");
            }
            user.setGender(dto.getGender());
        }
        user.setUpdateTime(LocalDateTime.now());
        baseMapper.updateById(user);
    }

    @Override
    public PageResult<UserVO> pageUsers(AdminUserQueryDTO dto) {
        // 1. 构建查询条件：用户名模糊搜索
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>()
                .like(StringUtils.hasText(dto.getUsername()), User::getUsername, dto.getUsername())
                .orderByDesc(User::getCreateTime);
        // 2. 分页查询
        Page<User> page = baseMapper.selectPage(new Page<>(dto.getPage(), dto.getSize()), wrapper);
        // 3. 转换为 VO（去掉密码字段）
        List<UserVO> voList = page.getRecords().stream()
                .map(this::toUserVO)
                .collect(Collectors.toList());
        return PageResult.of(voList, page.getTotal(), dto.getPage(), dto.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long userId) {
        User user = baseMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "用户不存在");
        }
        // 不允许删除管理员账号（属于权限限制，用 403 比 400 贴切）
        if ("ADMIN".equals(user.getRole())) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "不能删除管理员账号");
        }
        // 1. 该用户发的帖子：连带删评论、删别人给这些帖子点的赞，
        //    并清掉帖子详情缓存和点赞集合缓存（否则已删数据会残留在 Redis 里）
        List<Post> posts = postMapper.selectList(
                new LambdaQueryWrapper<Post>().eq(Post::getUserId, userId));
        for (Post post : posts) {
            Long postId = post.getId();
            commentMapper.delete(new LambdaQueryWrapper<Comment>().eq(Comment::getPostId, postId));
            likeRecordMapper.delete(new LambdaQueryWrapper<LikeRecord>().eq(LikeRecord::getPostId, postId));
            likeService.evictLikeCache(postId);
            postService.evictDetailCache(postId);
        }
        postMapper.delete(new LambdaQueryWrapper<Post>().eq(Post::getUserId, userId));

        // 2. 该用户给别人的点赞：这些帖子冗余的 like_count 要跟着回退，
        //    同时清掉对应帖子的点赞集合缓存，下次访问直接回源数据库重建
        List<LikeRecord> likedRecords = likeRecordMapper.selectList(
                new LambdaQueryWrapper<LikeRecord>().eq(LikeRecord::getUserId, userId));
        commentMapper.delete(new LambdaQueryWrapper<Comment>().eq(Comment::getUserId, userId));
        likeRecordMapper.delete(new LambdaQueryWrapper<LikeRecord>().eq(LikeRecord::getUserId, userId));
        List<Long> likedPostIds = likedRecords.stream()
                .map(LikeRecord::getPostId)
                .distinct()
                .collect(Collectors.toList());
        if (!likedPostIds.isEmpty()) {
            postMapper.update(null, new LambdaUpdateWrapper<Post>()
                    .in(Post::getId, likedPostIds)
                    .setSql("like_count = like_count - 1"));
            likedPostIds.forEach(likeService::evictLikeCache);
        }

        // 最后删除用户
        baseMapper.deleteById(userId);
    }

    /**
     * Entity 转 VO（BeanUtils 拷贝同名属性，注意 VO 中不要有 password）
     */
    private UserVO toUserVO(User user) {
        UserVO vo = new UserVO();
        BeanUtils.copyProperties(user, vo);
        return vo;
    }
}
