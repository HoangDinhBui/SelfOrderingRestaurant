package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Response.DinningTableResponseDTO.TableTransferNotificationDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.NotificationResponseDTO.NotificationResponseDTO;
import com.example.SelfOrderingRestaurant.WebSocket.NotificationWebSocketHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebSocketServiceTest {

    @Mock
    private NotificationWebSocketHandler webSocketHandler;

    @InjectMocks
    private WebSocketService webSocketService;

    @Test
    void delegatesAndSwallowsErrors() {
        NotificationResponseDTO dto = mock(NotificationResponseDTO.class);

        webSocketService.sendNotificationToActiveStaff(dto);
        verify(webSocketHandler).sendNotificationToStaff(dto);
        doThrow(new RuntimeException("ws err")).when(webSocketHandler).sendNotificationToStaff(dto);
        webSocketService.sendNotificationToActiveStaff(dto);

        webSocketService.sendNotificationToUser(7, dto);
        verify(webSocketHandler).sendNotificationToUser(7, dto);
        doThrow(new RuntimeException("ws err")).when(webSocketHandler).sendNotificationToUser(7, dto);
        webSocketService.sendNotificationToUser(7, dto);

        webSocketService.sendTableTransferNotification(1, 2);
        verify(webSocketHandler).sendTableTransferNotification(any(TableTransferNotificationDTO.class));
        doThrow(new RuntimeException("ws err")).when(webSocketHandler).sendTableTransferNotification(any());
        webSocketService.sendTableTransferNotification(1, 2);

        webSocketService.sendNotificationToCustomer(5, dto);
        verify(webSocketHandler).sendNotificationToCustomer(eq(5), eq(dto));
        doThrow(new RuntimeException("ws err")).when(webSocketHandler).sendNotificationToCustomer(5, dto);
        webSocketService.sendNotificationToCustomer(5, dto);
    }
}
