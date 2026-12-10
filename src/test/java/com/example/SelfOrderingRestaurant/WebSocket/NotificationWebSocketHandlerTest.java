package com.example.SelfOrderingRestaurant.WebSocket;

import com.example.SelfOrderingRestaurant.Dto.Response.NotificationResponseDTO.NotificationResponseDTO;
import com.example.SelfOrderingRestaurant.Enum.NotificationType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

public class NotificationWebSocketHandlerTest {

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private NotificationWebSocketHandler handler;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void testCustomerNotification() throws Exception {
        // Mock session
        WebSocketSession mockSession = mock(WebSocketSession.class);
        when(mockSession.getId()).thenReturn("session-1");
        when(mockSession.isOpen()).thenReturn(true);
        when(mockSession.getUri()).thenReturn(new URI("ws://localhost/ws?userType=CUSTOMER&tableNumber=5"));
        when(mockSession.getAttributes()).thenReturn(new HashMap<>());

        // Connect customer
        handler.afterConnectionEstablished(mockSession);

        // Prepare notification
        NotificationResponseDTO notification = new NotificationResponseDTO() {
            @Override public Integer getNotificationId() { return 1; }
            @Override public String getTitle() { return "Test"; }
            @Override public String getContent() { return "Order updated"; }
            @Override public Boolean getIsRead() { return false; }
            @Override public NotificationType getType() { return NotificationType.OTHER; }
            @Override public LocalDateTime getCreateAt() { return LocalDateTime.now(); }
            @Override public Integer getTableNumber() { return 5; }
            @Override public Integer getOrderId() { return 100; }
            @Override public String toJson() { return "{\"title\":\"Test\"}"; }
        };

        // Send notification
        handler.sendNotificationToCustomer(5, notification);

        // Verify message was sent
        ArgumentCaptor<TextMessage> messageCaptor = ArgumentCaptor.forClass(TextMessage.class);
        verify(mockSession, times(1)).sendMessage(messageCaptor.capture());
        assertTrue(messageCaptor.getValue().getPayload().contains("Test"));

        // Disconnect
        handler.afterConnectionClosed(mockSession, org.springframework.web.socket.CloseStatus.NORMAL);
    }

    @Test
    void staffAndAdminBroadcastsAndPingPong() throws Exception {
        WebSocketSession staff = mock(WebSocketSession.class);
        when(staff.getId()).thenReturn("s-1");
        when(staff.isOpen()).thenReturn(true);
        when(staff.getUri()).thenReturn(new URI("ws://localhost/ws?userType=STAFF&userId=10"));

        WebSocketSession admin = mock(WebSocketSession.class);
        when(admin.getId()).thenReturn("a-1");
        when(admin.isOpen()).thenReturn(true);
        when(admin.getUri()).thenReturn(new URI("ws://localhost/ws?userType=ADMIN&userId=1"));

        WebSocketSession closedStaff = mock(WebSocketSession.class);
        when(closedStaff.getId()).thenReturn("s-2");
        when(closedStaff.isOpen()).thenReturn(false);
        when(closedStaff.getUri()).thenReturn(new URI("ws://localhost/ws?userType=STAFF&userId=11"));

        handler.afterConnectionEstablished(staff);
        handler.afterConnectionEstablished(admin);
        handler.afterConnectionEstablished(closedStaff);

        when(objectMapper.writeValueAsString(any())).thenReturn("{\"ok\":true}");

        NotificationResponseDTO notif = mock(NotificationResponseDTO.class);
        when(notif.toJson()).thenReturn("{\"title\":\"Call\"}");

        handler.sendNotificationToUser(10, notif);
        handler.sendNotificationToUser(999, notif);
        handler.sendNotificationToStaff(notif);
        handler.sendTableTransferNotification(
                new com.example.SelfOrderingRestaurant.Dto.Response.DinningTableResponseDTO.TableTransferNotificationDTO(1, 2));
        handler.sendNotificationToCustomer(999, notif);

        verify(staff, times(3)).sendMessage(any(TextMessage.class));
        verify(admin, times(2)).sendMessage(any(TextMessage.class));
        verify(closedStaff, never()).sendMessage(any());

        // PING -> PONG and arbitrary text
        handler.handleTextMessage(staff, new TextMessage("{\"type\":\"PING\"}"));
        verify(staff).sendMessage(argThat((TextMessage m) -> "PONG".equals(m.getPayload())));
        handler.handleTextMessage(staff, new TextMessage("hello"));
        handler.handleTransportError(staff, new RuntimeException("drop"));

        // IOException branch
        doThrow(new IOException("write fail")).when(staff).sendMessage(any());
        handler.sendNotificationToStaff(notif);
        handler.sendNotificationToUser(10, notif);
        handler.sendTableTransferNotification(
                new com.example.SelfOrderingRestaurant.Dto.Response.DinningTableResponseDTO.TableTransferNotificationDTO(1, 2));

        handler.afterConnectionClosed(staff, org.springframework.web.socket.CloseStatus.NORMAL);
        handler.afterConnectionClosed(admin, org.springframework.web.socket.CloseStatus.NORMAL);
        handler.afterConnectionClosed(closedStaff, org.springframework.web.socket.CloseStatus.NORMAL);
    }

    @Test
    void invalidHandshakeQueriesCloseWithBadData() throws Exception {
        String[] badUris = {
                "ws://localhost/ws?userType=STAFF&userId=abc",
                "ws://localhost/ws?userType=STAFF",
                "ws://localhost/ws?userType=ADMIN&userId=xyz",
                "ws://localhost/ws?userType=ADMIN",
                "ws://localhost/ws?userType=CUSTOMER&tableNumber=abc",
                "ws://localhost/ws?userType=CUSTOMER",
                "ws://localhost/ws?userType=UNKNOWN",
                "ws://localhost/ws"
        };
        for (String uri : badUris) {
            WebSocketSession bad = mock(WebSocketSession.class);
            when(bad.getUri()).thenReturn(new URI(uri));
            handler.afterConnectionEstablished(bad);
            verify(bad).close(org.springframework.web.socket.CloseStatus.BAD_DATA);
        }
    }
}
