package com.marketing.generator.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 基于数据库的调度器锁，保证多实例下同一调度任务只执行一次。
 */
@Mapper
public interface SchedulerLockMapper {

    @Update("UPDATE scheduler_lock SET locked_by = #{owner}, "
            + "locked_until = DATE_ADD(NOW(), INTERVAL #{seconds} SECOND) "
            + "WHERE name = #{name} AND (locked_until IS NULL OR locked_until < NOW())")
    int tryAcquire(@Param("name") String name,
                   @Param("owner") String owner,
                   @Param("seconds") int seconds);

    @Insert("INSERT INTO scheduler_lock(name, locked_by, locked_until) "
            + "VALUES(#{name}, #{owner}, DATE_ADD(NOW(), INTERVAL #{seconds} SECOND))")
    int insertLock(@Param("name") String name,
                   @Param("owner") String owner,
                   @Param("seconds") int seconds);

    @Update("UPDATE scheduler_lock SET locked_until = NOW() "
            + "WHERE name = #{name} AND locked_by = #{owner}")
    int release(@Param("name") String name, @Param("owner") String owner);
}
