package org.example.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 测试要求（评级 A/B/C 时下拉可选的内容库）。
 * content 作为主键，天然去重；recorder 为写入者（登录后本地记录，服务端不可改）。
 */
@Data
@TableName("test_require")
public class TestRequire {

    @TableId
    @TableField("content")
    private String content;

    @TableField("recorder")
    private String recorder;
}
