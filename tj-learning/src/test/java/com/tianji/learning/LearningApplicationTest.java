package com.tianji.learning;

import com.tianji.api.client.course.CatalogueClient;
import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.course.CataSimpleInfoDTO;
import com.tianji.api.dto.user.UserDTO;
import groovy.util.logging.Slf4j;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@lombok.extern.slf4j.Slf4j
@SpringBootTest
@Slf4j
class LearningApplicationTest {
    @Autowired
    private CatalogueClient catalogueClient;
    @Autowired
    private UserClient userClient;

    @Test
    void catalogueClientTest() {
        Long i = 15L;
        Long j = 17L;
        List<CataSimpleInfoDTO> cataSimpleInfoDTOS = catalogueClient.batchQueryCatalogue(List.of(i, j));
        log.info("章节信息：{}", cataSimpleInfoDTOS.toString());
    }

    @Test
    void userClientTest() {
        List<UserDTO> userDTOS = userClient.queryUserByIds(List.of(0L, 1L, 123L, 1548889371405492225L));
        log.info("用户信息：{}", userDTOS);
    }
}