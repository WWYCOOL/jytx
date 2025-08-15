package com.tianji.learning.mq;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor(staticName = "of")
@NoArgsConstructor
public class SignInMessage {
    //用户id
    private Long userId;
    //增加的积分
    private int points;
}
