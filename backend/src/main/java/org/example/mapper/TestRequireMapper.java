package org.example.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.*;
import org.example.entity.TestRequire;

import java.util.List;

@Mapper
public interface TestRequireMapper extends BaseMapper<TestRequire> {

    @Select("SELECT * FROM test_require ORDER BY recorder ASC, content ASC")
    List<TestRequire> selectAll();

    @Select("SELECT content FROM test_require ORDER BY recorder ASC, content ASC")
    List<String> selectAllContent();

    @Insert("INSERT INTO test_require (content, recorder) VALUES (#{content}, #{recorder})")
    int insertRequire(TestRequire require);

    @Update("UPDATE test_require SET content = #{content} WHERE content = #{oldContent}")
    int updateRequire(@Param("oldContent") String oldContent, @Param("content") String content);

    @Delete("DELETE FROM test_require WHERE content = #{content}")
    int deleteByContent(@Param("content") String content);

    @Select("SELECT COUNT(*) FROM test_require")
    long countAll();

    @Select("SELECT COUNT(*) FROM test_require WHERE content = #{content}")
    long countByContent(@Param("content") String content);

    @Select("<script>" +
            "SELECT * FROM test_require WHERE 1=1" +
            "<if test='keyword != null and keyword != \"\"'> AND content LIKE CONCAT('%', #{keyword}, '%')</if>" +
            "<if test='recorder != null and recorder != \"\"'> AND recorder LIKE CONCAT('%', #{recorder}, '%')</if>" +
            " ORDER BY recorder ASC, content ASC" +
            " LIMIT #{size} OFFSET #{offset}" +
            "</script>")
    List<TestRequire> searchRequires(@Param("keyword") String keyword,
                                     @Param("recorder") String recorder,
                                     @Param("size") int size,
                                     @Param("offset") int offset);

    @Select("<script>" +
            "SELECT COUNT(*) FROM test_require WHERE 1=1" +
            "<if test='keyword != null and keyword != \"\"'> AND content LIKE CONCAT('%', #{keyword}, '%')</if>" +
            "<if test='recorder != null and recorder != \"\"'> AND recorder LIKE CONCAT('%', #{recorder}, '%')</if>" +
            "</script>")
    long countSearch(@Param("keyword") String keyword,
                     @Param("recorder") String recorder);
}
