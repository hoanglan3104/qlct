package vn.hoanglan.qlct.data.remote;

import android.util.Base64;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Gửi email trực tiếp qua Gmail SMTP bằng tài khoản Gmail đã cấu hình.
 */
public class GmailSmtpSender {
    private static final String SMTP_HOST = "smtp.gmail.com";
    private static final int SMTP_PORT = 465;
    private static final String SENDER_EMAIL = "hoanglan3104@gmail.com";
    private static final String SENDER_PASS = "jjemvogyrphisoju";

    public static void sendEmail(String toEmail, String subject, String bodyText) throws Exception {
        SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
        try (SSLSocket socket = (SSLSocket) factory.createSocket(SMTP_HOST, SMTP_PORT)) {
            socket.setSoTimeout(10000);
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

            readResponse(reader, "220");

            sendCmd(writer, "EHLO localhost");
            readResponse(reader, "250");

            sendCmd(writer, "AUTH LOGIN");
            readResponse(reader, "334");

            sendCmd(writer, Base64.encodeToString(SENDER_EMAIL.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
            readResponse(reader, "334");

            sendCmd(writer, Base64.encodeToString(SENDER_PASS.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
            readResponse(reader, "235");

            sendCmd(writer, "MAIL FROM: <" + SENDER_EMAIL + ">");
            readResponse(reader, "250");

            sendCmd(writer, "RCPT TO: <" + toEmail + ">");
            readResponse(reader, "250");

            sendCmd(writer, "DATA");
            readResponse(reader, "354");

            writer.print("From: =?UTF-8?B?" + Base64.encodeToString("Nếp - Quản lý chi tiêu".getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP) + "?= <" + SENDER_EMAIL + ">\r\n");
            writer.print("To: <" + toEmail + ">\r\n");
            writer.print("Subject: =?UTF-8?B?" + Base64.encodeToString(subject.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP) + "?=\r\n");
            writer.print("MIME-Version: 1.0\r\n");
            writer.print("Content-Type: text/plain; charset=UTF-8\r\n\r\n");
            writer.print(bodyText);
            writer.print("\r\n.\r\n");
            writer.flush();

            readResponse(reader, "250");

            sendCmd(writer, "QUIT");
        }
    }

    public static void sendOtpEmail(String toEmail, String otpCode) throws Exception {
        String subject = "[Nếp] Mã OTP đặt lại mật khẩu: " + otpCode;
        String body = "Chào bạn,\r\n\r\nMã xác thực OTP 6 số để đặt lại mật khẩu ứng dụng Nếp của bạn là: " + otpCode + "\r\n\r\nMã có hiệu lực trong vòng 10 phút. Vui lòng không chia sẻ mã này cho bất kỳ ai.\r\n";
        sendEmail(toEmail, subject, body);
    }

    private static void sendCmd(PrintWriter writer, String cmd) {
        writer.print(cmd + "\r\n");
        writer.flush();
    }

    private static void readResponse(BufferedReader reader, String expectedCode) throws Exception {
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.length() >= 3 && line.substring(0, 3).equals(expectedCode)) {
                if (line.length() == 3 || line.charAt(3) == ' ') {
                    return;
                }
            } else if (line.startsWith("4") || line.startsWith("5")) {
                throw new Exception("SMTP Lỗi: " + line);
            }
        }
        throw new Exception("Không nhận được phản hồi đúng từ máy chủ SMTP");
    }
}
