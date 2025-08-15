package com.tianji.learning.service.impl;

import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.user.UserDTO;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.constants.LearningConstant;
import com.tianji.learning.constants.RedisConstant;
import com.tianji.learning.domain.po.PointsBoard;
import com.tianji.learning.domain.query.PointsBoardQuery;
import com.tianji.learning.domain.vo.PointsBoardItemVO;
import com.tianji.learning.domain.vo.PointsBoardVO;
import com.tianji.learning.mapper.PointsBoardMapper;
import com.tianji.learning.service.IPointsBoardService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.learning.util.TableInfoContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.BoundZSetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import javax.validation.constraints.Min;
import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>
 * 学霸天梯榜 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-22
 */
@Service
@RequiredArgsConstructor
public class PointsBoardServiceImpl extends ServiceImpl<PointsBoardMapper, PointsBoard> implements IPointsBoardService {
    private final StringRedisTemplate redisTemplate;
    private final UserClient userClient;

    @Override
    public PointsBoardVO getPointsBoardBySeason(PointsBoardQuery query) {
        //1.判断是否查询当前赛季
        Long season = query.getSeason();
        boolean isCurrent = season == null || season == 0;
        // 2.获取Redis的Key
        String key = RedisConstant.POINTS_BOARD_KEY_PREFIX + DateUtils.now().format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);
        // 2.1查询我的积分和排名
        PointsBoard myBoard = isCurrent ? queryMyCurrentBoard(key) : // 查询我的当前榜单（Redis）
                queryMyHistoryBoard(season); // 查询我的历史榜单（MySQL）
        // 3.查询榜单列表
        List<PointsBoard> list = isCurrent ?
                queryCurrentBoardList(key, query.getPageNo(), query.getPageSize()) :
                queryHistoryBoardList(query);
        // 4.封装VO
        PointsBoardVO vo = new PointsBoardVO();
        //4.1处理我的信息
        if (myBoard != null) {
            vo.setRank(myBoard.getRank());
            vo.setPoints(myBoard.getPoints());
        }
        if (CollUtils.isEmpty(list)) {
            return vo;
        }
        //4.2处理榜单列表
        //封装用户id
        Set<Long> userIds = list.stream().map(PointsBoard::getUserId).collect(Collectors.toSet());
        //获取用户信息
        List<UserDTO> userDTOS = userClient.queryUserByIds(userIds);
        Map<Long, String> userInfo = new HashMap<>();
        if (CollUtils.isNotEmpty(userDTOS)) {
            userInfo = userDTOS.stream().collect(Collectors.toMap(UserDTO::getId, UserDTO::getName));
        }
        List<PointsBoardItemVO> pointsBoardItemVOS = new ArrayList<>();
        for (PointsBoard pointsBoard : list) {
            PointsBoardItemVO pointsBoardItemVO = new PointsBoardItemVO();
            pointsBoardItemVO.setRank(pointsBoard.getRank());
            pointsBoardItemVO.setPoints(pointsBoard.getPoints());
            pointsBoardItemVO.setName(userInfo.get(pointsBoard.getUserId()));
            pointsBoardItemVOS.add(pointsBoardItemVO);
        }
        vo.setBoardList(pointsBoardItemVOS);
        return vo;
    }

    @Override
    public void createPointsBoardTable(String tableName) {
        baseMapper.createPointsBoardTable(tableName);
    }

    @Override
    public List<PointsBoard> queryCurrentBoardList(String key,
                                                   @Min(value = 1, message = "页码不能小于1") Integer pageNo,
                                                   @Min(value = 1, message = "每页查询数量不能小于1") Integer pageSize) {
        //设置分页
        int from = (pageNo - 1) * pageSize;
        //查询分页数据
        Set<ZSetOperations.TypedTuple<String>> page = redisTemplate.opsForZSet()
                .reverseRangeWithScores(key, from, from + pageSize - 1);
        if (page == null) {
            return CollUtils.emptyList();
        }
        //返回数据
        int rank = from + 1;
        List<PointsBoard> pointsBoards = new ArrayList<>();
        for (ZSetOperations.TypedTuple<String> tuple : page) {
            String userId = tuple.getValue();
            Double points = tuple.getScore();
            if (userId == null || points == null) {
                continue;
            }
            PointsBoard p = new PointsBoard();
            p.setUserId(Long.valueOf(userId));
            p.setPoints(points.intValue());
            p.setRank(rank++);
            pointsBoards.add(p);
        }
        return pointsBoards;
    }

    private PointsBoard queryMyCurrentBoard(String key) {
        Long userId = UserContext.getUser();
        //将key绑定ZSet
        BoundZSetOperations<String, String> result = redisTemplate.boundZSetOps(key);
        //获取排名
        Long rank = result.reverseRank(userId.toString());
        Double point = result.score(userId.toString());
        PointsBoard pointsBoard = new PointsBoard();
        pointsBoard.setUserId(userId);
        pointsBoard.setPoints(point == null ? 0 : point.intValue());
        pointsBoard.setRank(rank == null ? 0 : rank.intValue() + 1);
        return pointsBoard;
    }

    private PointsBoard queryMyHistoryBoard(Long season) {
        //动态获取赛季表名
        TableInfoContext.setInfo(LearningConstant.POINTS_BOARD_TABLE_PREFIX + season);
        //获取用户id
        Long userId = UserContext.getUser();
        PointsBoard myBoard = lambdaQuery().eq(PointsBoard::getUserId, userId).one();
        if (myBoard == null) {
            return null;
        }
        TableInfoContext.removeInfo();
        myBoard.setRank(myBoard.getId().intValue());
        return myBoard;
    }

    private List<PointsBoard> queryHistoryBoardList(PointsBoardQuery query) {
        //动态获取赛季表名
        TableInfoContext.setInfo(LearningConstant.POINTS_BOARD_TABLE_PREFIX + query.getSeason());
        List<PointsBoard> list = list();
        list.forEach(p -> {
            p.setRank(p.getId().intValue());
        });
        TableInfoContext.removeInfo();
        return list;
    }


}
