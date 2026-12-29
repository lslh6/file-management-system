package com.example.uploadingfiles.storage.mapper;

import com.example.uploadingfiles.storage.FileDisplay;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface FileMapper {

    @Insert("""
    INSERT INTO file_display
    (file_name, file_size, upload_time, path)
    VALUES
    (#{fileName}, #{fileSize}, #{uploadTime}, #{path})
    """)
    int store(FileDisplay fileDisplay);

    @Delete("DELETE FROM file_display WHERE file_name = #{filename}")
    int delete(@Param("filename") String filename);

    @Select("""
    SELECT id, file_name AS fileName,
           file_size AS fileSize,
           upload_time AS uploadTime, path
    FROM file_display
    WHERE LOCATE(LOWER(TRIM(#{keyword})), LOWER(file_name)) > 0
    ORDER BY id
    """)
    List<FileDisplay> select(@Param("keyword") String keyword);
}