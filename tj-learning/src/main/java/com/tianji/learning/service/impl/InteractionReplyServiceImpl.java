package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.client.remark.RemarkClient;
import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.user.UserDTO;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.ReplyDTO;

import com.tianji.learning.domain.po.InteractionQuestion;
import com.tianji.learning.domain.po.InteractionReply;
import com.tianji.learning.domain.query.ReplyPageQuery;
import com.tianji.learning.domain.vo.ReplyVO;
import com.tianji.learning.mapper.InteractionQuestionMapper;
import com.tianji.learning.mapper.InteractionReplyMapper;
import com.tianji.learning.service.IInteractionReplyService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>
 * 互动问题的回答或评论 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-15
 */
@Service
@RequiredArgsConstructor
public class InteractionReplyServiceImpl extends ServiceImpl<InteractionReplyMapper, InteractionReply> implements IInteractionReplyService {
    private final InteractionQuestionMapper questionMapper;
    private final UserClient userClient;
    private final RemarkClient remarkClient;
    private final RabbitMqHelper mqHelper;

    @Override
    public void addReply(ReplyDTO replyDTO) {
        LambdaUpdateWrapper<InteractionQuestion> lambdaUpdateWrapper = new LambdaUpdateWrapper<>();
        lambdaUpdateWrapper.setSql("answer_times=answer_times+1")
                .eq(InteractionQuestion::getId, replyDTO.getQuestionId());
        questionMapper.update(null, lambdaUpdateWrapper);
        InteractionReply reply = BeanUtils.copyBean(replyDTO, InteractionReply.class);
        reply.setUserId(UserContext.getUser());
        save(reply);
        //发送mq消息异步新增积分
        mqHelper.send(MqConstants.Exchange.LEARNING_EXCHANGE, MqConstants.Key.WRITE_REPLY, UserContext.getUser());
    }

    @Override
    public PageDTO<ReplyVO> ReplyPageQuery(ReplyPageQuery query) {
        // 1.参数校验，课程id和小节id不能都为空
        Long questionId = query.getQuestionId();
        Long answerId = query.getAnswerId();
        if (questionId == null && answerId == null) {
            throw new BadRequestException("课程id和小节id不能都为空");
        }
        //2.分页查询
        Page<InteractionReply> page = lambdaQuery()
                .eq(questionId != null, InteractionReply::getQuestionId, questionId)
                .eq(answerId != null, InteractionReply::getAnswerId, answerId)
                .eq(InteractionReply::getHidden, false)
                .page(query.toMpPage("liked_times", true));
        List<InteractionReply> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }
        //3.获取提问用户和被评论用户信息
        HashSet<Long> userIds = new HashSet<>();
        for (InteractionReply reply : records) {
            userIds.add(reply.getUserId());
            userIds.add(reply.getTargetUserId());
        }
        userIds.remove(null);
        Map<Long, UserDTO> userInfo = new HashMap<>();
        List<UserDTO> userDTOS = userClient.queryUserByIds(userIds);
        if (CollUtils.isNotEmpty(userDTOS)) {
            userInfo = userDTOS.stream().collect(Collectors.toMap(UserDTO::getId, u -> u));
        }
        //获取点赞信息
        //获取当前页面的id存为集合
        Set<Long> bizId = records.stream().map(InteractionReply::getId).collect(Collectors.toSet());
        //获取当前页面的点赞的回复id
        Set<Long> bizLiked = remarkClient.isBizLiked(bizId);
        //4.封装vo
        List<ReplyVO> voList = new ArrayList<>();
        for (InteractionReply reply : records) {

            ReplyVO replyVO = BeanUtils.copyProperties(reply, ReplyVO.class);
            if (replyVO.getAnonymity().equals(false)) {
                UserDTO user = userInfo.get(replyVO.getUserId());
                replyVO.setUserId(user.getId());
                replyVO.setUserName(user.getName());
                replyVO.setUserIcon(user.getIcon());
            } else {
                replyVO.setUserId(null);
            }
            //回复的目标用户id
            UserDTO replyUserInfo = userInfo.get(reply.getTargetUserId());
            if (replyUserInfo != null) {
                replyVO.setTargetUserName(replyUserInfo.getName());
            }
            replyVO.setHidden(null);
            //封装点赞信息
            if (bizLiked != null) {
                replyVO.setLiked(bizLiked.contains(reply.getId()));
            }
            voList.add(replyVO);
        }
        return PageDTO.of(page, voList);
    }

    @Override
    public PageDTO<ReplyVO> ReplyAdminPageQuery(ReplyPageQuery query) {
        // 1.参数校验，课程id和小节id不能都为空
        Long questionId = query.getQuestionId();
        Long answerId = query.getAnswerId();
        if (questionId == null && answerId == null) {
            throw new BadRequestException("课程id和小节id不能都为空");
        }
        //2.分页查询
        Page<InteractionReply> page = lambdaQuery()
                .eq(questionId != null, InteractionReply::getQuestionId, questionId)
                .eq(answerId != null, InteractionReply::getAnswerId, answerId)
                .page(query.toMpPage("liked_times", true));
        List<InteractionReply> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }
        //3.获取提问用户和被评论用户信息
        HashSet<Long> userIds = new HashSet<>();
        for (InteractionReply reply : records) {
            userIds.add(reply.getUserId());
            userIds.add(reply.getTargetUserId());
        }
        userIds.remove(null);
        Map<Long, UserDTO> userInfo = new HashMap<>();
        List<UserDTO> userDTOS = userClient.queryUserByIds(userIds);
        if (CollUtils.isNotEmpty(userDTOS)) {
            userInfo = userDTOS.stream().collect(Collectors.toMap(UserDTO::getId, u -> u));
        }
        //获取点赞信息
        //获取当前页面的id存为集合
        Set<Long> bizId = records.stream().map(InteractionReply::getId).collect(Collectors.toSet());
        //获取当前页面的点赞的回复id
        Set<Long> bizLiked = remarkClient.isBizLiked(bizId);
        //4.封装vo
        List<ReplyVO> voList = new ArrayList<>();
        for (InteractionReply reply : records) {
            //查询回复数量
            Integer replyNum = lambdaQuery().eq(InteractionReply::getAnswerId, reply.getId()).count();
            ReplyVO replyVO = BeanUtils.copyProperties(reply, ReplyVO.class);
            //封装user
            UserDTO user = userInfo.get(replyVO.getUserId());
            replyVO.setUserId(user.getId());
            replyVO.setUserName(user.getName());
            replyVO.setUserIcon(user.getIcon());
            //回复的目标用户id
            UserDTO targetUserInfo = userInfo.get(reply.getTargetUserId());
            if (targetUserInfo != null) {
                replyVO.setTargetUserName(targetUserInfo.getName());
            }
            if (bizLiked != null) {
                replyVO.setLiked(bizLiked.contains(reply.getId()));
            }
            replyVO.setReplyTimes(replyNum);
            voList.add(replyVO);
        }
        return PageDTO.of(page, voList);

    }

    @Override
    public void updateHidden(Long id, Boolean hidden) {
        boolean success = lambdaUpdate()
                .eq(InteractionReply::getId, id)
                .set(InteractionReply::getHidden, hidden)
                .update();
    }

}
