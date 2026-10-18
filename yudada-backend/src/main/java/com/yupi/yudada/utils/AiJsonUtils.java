package com.yupi.yudada.utils;
import cn.hutool.json.JSONUtil;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
public final class AiJsonUtils {
    private AiJsonUtils() {}
    public static String extract(String response, boolean array) {
        if (response == null) throw new BusinessException(ErrorCode.OPERATION_ERROR, "AI 返回为空");
        int start = response.indexOf(array ? '[' : '{');
        int end = response.lastIndexOf(array ? ']' : '}');
        if (start < 0 || end < start) throw new BusinessException(ErrorCode.OPERATION_ERROR, "AI 返回格式无效，请重试");
        String json = response.substring(start, end + 1);
        try { if (array) JSONUtil.parseArray(json); else JSONUtil.parseObj(json); }
        catch (Exception e) { throw new BusinessException(ErrorCode.OPERATION_ERROR, "AI 返回格式无效，请重试"); }
        return json;
    }
}
