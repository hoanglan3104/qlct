package vn.hoanglan.qlct.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.remote.ErrorMapper;

public class ErrorMapperTest {

    @Test
    public void keepsVietnameseMessagesFromOwnSql() {
        ApiException e = ErrorMapper.map(400, "{\"code\":\"P0001\",\"message\":\"Mã mời không hợp lệ hoặc đã hết hạn\"}");
        assertEquals("Mã mời không hợp lệ hoặc đã hết hạn", e.getMessage());
        assertEquals("P0001", e.code);
    }

    @Test
    public void edgeFunctionErrors() {
        ApiException e = ErrorMapper.map(403, "{\"error\":\"consent_required\",\"message\":\"Cần đồng ý gửi ảnh cho dịch vụ AI trước\"}");
        assertEquals("consent_required", e.code);
        assertEquals("Cần đồng ý gửi ảnh cho dịch vụ AI trước", e.getMessage());
    }

    @Test
    public void translatesSystemErrors() {
        assertEquals("Bạn không có quyền thực hiện thao tác này.",
                ErrorMapper.map(403, "{\"code\":\"42501\",\"message\":\"new row violates row-level security policy\"}").getMessage());
        assertEquals("Email hoặc mật khẩu không đúng.",
                ErrorMapper.map(400, "{\"code\":400,\"error_code\":\"invalid_credentials\",\"msg\":\"Invalid login credentials\"}").getMessage());
        assertEquals("Email đã được sử dụng.",
                ErrorMapper.map(422, "{\"code\":422,\"error_code\":\"user_already_exists\",\"msg\":\"User already registered\"}").getMessage());
        assertEquals("Dữ liệu không hợp lệ.",
                ErrorMapper.map(400, "{\"code\":\"23514\",\"message\":\"new row violates check constraint\"}").getMessage());
        assertEquals("Máy chủ đang gặp lỗi, hãy thử lại sau.", ErrorMapper.map(502, "<html>").getMessage());
    }
}
