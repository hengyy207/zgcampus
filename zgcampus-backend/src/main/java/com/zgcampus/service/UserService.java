package com.zgcampus.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.zgcampus.common.PageResult;
import com.zgcampus.dto.AdminUserQueryDTO;
import com.zgcampus.dto.LoginDTO;
import com.zgcampus.dto.RegisterDTO;
import com.zgcampus.dto.UserUpdateDTO;
import com.zgcampus.entity.User;
import com.zgcampus.vo.LoginVO;
import com.zgcampus.vo.UserVO;

/**
 * 用户服务接口
 */
public interface UserService extends IService<User> {

    /**
     * 用户注册
     */
    void register(RegisterDTO dto);

    /**
     * 用户登录，成功返回 JWT Token
     */
    LoginVO login(LoginDTO dto);

    /**
     * 获取当前登录用户信息
     */
    UserVO getCurrentUserInfo();

    /**
     * 修改当前登录用户信息（头像、性别）
     */
    void updateCurrentUser(UserUpdateDTO dto);

    /**
     * [管理员] 分页查询用户列表
     */
    PageResult<UserVO> pageUsers(AdminUserQueryDTO dto);

    /**
     * [管理员] 删除用户（连带删除其帖子、评论、点赞）
     */
    void deleteUser(Long userId);
}
