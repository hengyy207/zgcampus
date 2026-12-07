package com.zgcampus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zgcampus.dto.ViewDeltaDTO;
import com.zgcampus.entity.Post;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 帖子 Mapper
 */
@Mapper
public interface PostMapper extends BaseMapper<Post> {

    /**
     * 批量累加浏览量：一条 SQL 完成多篇帖子的不同增量
     *
     * 用 CASE WHEN 把"每篇帖子要加多少"写进同一条 UPDATE 里，
     * 而不是循环 N 次 updateById —— 后者是 N 条 SQL + N 次网络往返，
     * 帖子一多就成了新的瓶颈（本想优化写压力，反而制造了更多写）
     *
     * 两个必须注意的点：
     * 1. 手写 SQL **不会**被 MyBatis-Plus 的逻辑删除机制接管，
     *    所以 deleted = 0 必须自己带上，否则会把已删除帖子的浏览量也改掉
     * 2. delta 是变量而不是 1，因为每篇帖子攒下的浏览量各不相同
     *
     * @param deltas 帖子ID + 待累加浏览量
     * @return 实际更新的行数
     */
    @Update("""
            <script>
            UPDATE post
            SET view_count = view_count + CASE id
            <foreach collection="deltas" item="d">
                WHEN #{d.id} THEN #{d.delta}
            </foreach>
            END
            WHERE id IN
            <foreach collection="deltas" item="d" open="(" separator="," close=")">
                #{d.id}
            </foreach>
            AND deleted = 0
            </script>
            """)
    int batchAddViewCount(@Param("deltas") List<ViewDeltaDTO> deltas);
}