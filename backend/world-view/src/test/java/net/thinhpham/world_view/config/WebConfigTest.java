package net.thinhpham.world_view.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import net.thinhpham.world_view.controller.NewsController;
import net.thinhpham.world_view.service.NewsService;

@WebMvcTest(NewsController.class)
public class WebConfigTest {
    @Autowired 
    private MockMvc mockMvc;
    @MockitoBean 
    private NewsService newsService;

    @Test 
    public void getNews_allowedOrigin_returnsAllowOriginHeader() throws Exception{
        // Arrange + Act + Assert
        mockMvc.perform(get("/api/news").header("Origin", "http://localhost:4200"))
            .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
    }
    
    @Test 
    public void getNews_otherOrigin_isRejected() throws Exception{
        // Arrange + Act + Assert
        mockMvc.perform(get("/api/news").header("Origin", "http://thinh.test.com"))
            .andExpect(status().isForbidden())
            .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
