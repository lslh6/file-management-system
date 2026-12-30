package com.example.uploadingfiles.storage.mapper;

import com.example.uploadingfiles.storage.FileInfo;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface FileMapper {

    // 新增文件信息
    @Insert("""
        INSERT INTO file_info (filename, fileSize, uploadTime, path)
        VALUES (#{filename}, #{fileSize}, #{uploadTime}, #{path})
        """)
    int store(FileInfo fileInfo);

    // 查询全部文件或根据关键词搜索
    @Select("""
        SELECT filename, fileSize, uploadTime, path, id
        FROM file_info
        WHERE LOCATE(LOWER(TRIM(COALESCE(#{keyword}, ''))), LOWER(filename)) > 0
        ORDER BY id DESC
        """)
    List<FileInfo> select(@Param("keyword") String keyword);

    // 根据id查询文件名
    @Select("SELECT filename FROM file_info WHERE id = #{id}")
    String findFilenameById(@Param("id") Long id);

    // 根据id删除文件记录
    @Delete("DELETE FROM file_info WHERE id = #{id} AND filename = #{filename}")
    int delete(@Param("id") Long id,
               @Param("filename") String filename);
}