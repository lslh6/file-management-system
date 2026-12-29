package com.example.uploadingfiles.mapper;

import java.util.List;

import com.example.uploadingfiles.storage.FileInfo;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface FileInfoMapper {

    @Insert("""
      INSERT INTO file_info (filename, file_size, upload_time)
      VALUES (#{filename}, #{fileSize}, #{uploadTime})
      """)
    int insert(FileInfo fileInfo);

    @Select("""
      SELECT id, filename, file_size, upload_time
      FROM file_info
      WHERE LOCATE(LOWER(TRIM(#{keyword})), LOWER(filename)) > 0
      ORDER BY id
      """)
    List<FileInfo> selectByKeyword(@Param("keyword") String keyword);

    @Delete("DELETE FROM file_info WHERE filename = #{filename}")
    int deleteByFilename(@Param("filename") String filename);
}
