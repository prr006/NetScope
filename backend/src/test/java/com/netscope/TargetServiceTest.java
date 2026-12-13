package com.netscope;

import com.netscope.dto.*;import com.netscope.model.*;import com.netscope.repository.TargetRepository;import com.netscope.service.*;
import org.junit.jupiter.api.*;import org.junit.jupiter.api.extension.ExtendWith;import org.mockito.*;import org.mockito.junit.jupiter.MockitoExtension;import org.springframework.web.server.ResponseStatusException;
import java.net.URI;import java.util.UUID;import static org.junit.jupiter.api.Assertions.*;import static org.mockito.ArgumentMatchers.*;import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class TargetServiceTest {
 @Mock TargetRepository repository;@Mock NetworkSafety safety;private TargetService service;
 @BeforeEach void setup(){service=new TargetService(repository,safety);lenient().when(repository.save(any())).thenAnswer(inv->{ MonitoredTarget t=inv.getArgument(0);if(t.getId()==null)t.setId(UUID.randomUUID());return t;});}
 @Test void createsValidatedHttpTarget(){when(safety.validateUrl("https://status.example/health")).thenReturn(URI.create("https://status.example/health"));when(repository.existsByUrl(anyString())).thenReturn(false);TargetRequest request=new TargetRequest("Status API",TargetType.HTTP,"https://status.example/health",null,null,"GET",200,299,1500,4000,60,true);TargetDto dto=service.create(request);assertEquals("Status API",dto.name());assertEquals(TargetType.HTTP,dto.type());assertEquals(TargetStatus.UNKNOWN,dto.currentStatus());assertTrue(dto.enabled());verify(repository).save(any(MonitoredTarget.class));}
 @Test void rejectsHttpConfigurationWithTcpFields(){TargetRequest request=new TargetRequest("Invalid",TargetType.HTTP,"https://status.example", "host.example",80,"GET",200,299,1000,1000,60,true);assertThrows(ResponseStatusException.class,()->service.create(request));verify(repository,never()).save(any());}
 @Test void rejectsInvertedExpectedStatusRange(){when(safety.validateUrl(anyString())).thenReturn(URI.create("https://status.example/health"));TargetRequest request=new TargetRequest("Invalid range",TargetType.HTTP,"https://status.example/health",null,null,"GET",500,200,1000,1000,60,true);assertThrows(ResponseStatusException.class,()->service.create(request));verify(repository,never()).save(any());}
}
