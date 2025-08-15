package com.tianji.learning.service.impl;

import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.learning.domain.po.PointsBoardSeason;
import com.tianji.learning.domain.vo.PointsBoardSeasonVO;
import com.tianji.learning.mapper.PointsBoardSeasonMapper;
import com.tianji.learning.service.IPointsBoardSeasonService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-22
 */
@Service
public class PointsBoardSeasonServiceImpl extends ServiceImpl<PointsBoardSeasonMapper, PointsBoardSeason> implements IPointsBoardSeasonService {

    @Override
    public List<PointsBoardSeasonVO> getPointsBoardSeason() {
        List<PointsBoardSeason> result = list();
        if (CollUtils.isEmpty(result)) {
            return CollUtils.emptyList();
        }
        List<PointsBoardSeasonVO> vos = new ArrayList<>();

        for (PointsBoardSeason pointsBoardSeason : result) {
            PointsBoardSeasonVO vo = BeanUtils.copyBean(pointsBoardSeason, PointsBoardSeasonVO.class);
            vos.add(vo);
        }
        return vos;
    }

    @Override
    public Integer querySeasonByTime(LocalDateTime time) {
        //获取月份的开始和结束日期
        LocalDate monthBegin = DateUtils.getMonthBegin(time.toLocalDate());
        LocalDate monthEnd = DateUtils.getMonthEnd(time.toLocalDate());
        Optional<PointsBoardSeason> pointsBoardSeason = lambdaQuery()
                .eq(PointsBoardSeason::getBeginTime, monthBegin)
                .eq(PointsBoardSeason::getEndTime, monthEnd)
                .oneOpt();
        System.out.println("123");
        return pointsBoardSeason.map(PointsBoardSeason::getId).orElse(null);
    }
}
