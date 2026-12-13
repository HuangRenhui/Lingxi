package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.AdminReferralRuleSaveRequest;
import com.lingxi.entity.ReferralRelation;
import com.lingxi.entity.ReferralRule;
import com.lingxi.entity.SysUser;
import com.lingxi.mapper.ReferralRelationMapper;
import com.lingxi.mapper.ReferralRuleMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.AdminReferralService;
import com.lingxi.service.WalletService;
import com.lingxi.vo.AdminReferralVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理端推荐管理实现。
 *
 * <p>一期只做记录查询、规则配置与手动发放；邀请关系自动生成、首充自动发奖与用户端收益页待后续。</p>
 */
@Service
@RequiredArgsConstructor
public class AdminReferralServiceImpl implements AdminReferralService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_USER_FILTER = 200;
    private static final Set<String> STATUSES = new HashSet<>(Arrays.asList("PENDING", "GRANTED", "VOID"));
    private static final Set<String> CONDITIONS = new HashSet<>(Arrays.asList("REGISTER", "FIRST_PAY"));
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ReferralRelationMapper relationMapper;
    private final ReferralRuleMapper ruleMapper;
    private final SysUserMapper sysUserMapper;
    private final WalletService walletService;

    @Override
    @Transactional(readOnly = true)
    public AdminReferralVO summary(int page, int size, String status, String keyword) {
        requireAdmin();
        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        String statusFilter = normalizeStatus(status);
        String likeKeyword = StringUtils.hasText(keyword) ? escapeLike(keyword.trim()) : null;
        List<Long> keywordUserIds = likeKeyword == null ? null : findUserIds(likeKeyword);

        LambdaQueryWrapper<ReferralRelation> wrapper = new LambdaQueryWrapper<ReferralRelation>()
                .eq(statusFilter != null, ReferralRelation::getStatus, statusFilter)
                .orderByDesc(ReferralRelation::getId);
        if (likeKeyword != null) {
            wrapper.and(inner -> {
                inner.like(ReferralRelation::getNote, likeKeyword)
                        .or().like(ReferralRelation::getChannel, likeKeyword);
                if (keywordUserIds != null && !keywordUserIds.isEmpty()) {
                    inner.or().in(ReferralRelation::getInviterUserId, keywordUserIds)
                            .or().in(ReferralRelation::getInviteeUserId, keywordUserIds);
                }
            });
        }
        Page<ReferralRelation> result = relationMapper.selectPage(new Page<>(current, pageSize), wrapper);
        List<ReferralRelation> rows = result.getRecords();
        List<Long> userIds = rows.stream()
                .flatMap(row -> java.util.stream.Stream.of(row.getInviterUserId(), row.getInviteeUserId()))
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, SysUser> users = loadUsers(userIds);

        AdminReferralVO.Paged<AdminReferralVO.Record> paged = new AdminReferralVO.Paged<>();
        paged.setList(rows.stream().map(row -> toRecord(row, users)).collect(Collectors.toList()));
        paged.setTotal(result.getTotal());
        paged.setPage(current);
        paged.setSize(pageSize);

        AdminReferralVO vo = new AdminReferralVO();
        vo.setRecords(paged);
        vo.setStats(buildStats());
        vo.setRules(toRule(currentRule()));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminReferralVO.Record grant(Long id) {
        requireAdmin();
        ReferralRelation relation = id == null ? null : relationMapper.selectById(id);
        if (relation == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        if ("GRANTED".equals(relation.getStatus())) {
            return toRecord(relation, loadUsers(Arrays.asList(
                    relation.getInviterUserId(), relation.getInviteeUserId())));
        }
        if (!"PENDING".equals(relation.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        BigDecimal reward = relation.getReward() == null ? BigDecimal.ZERO : relation.getReward();
        if (reward.compareTo(BigDecimal.ZERO) <= 0 || relation.getInviterUserId() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        String bizNo = "REFERRAL-" + relation.getId();
        walletService.credit(relation.getInviterUserId(), reward, "REWARD",
                "推荐奖励 · 邀请关系 #" + relation.getId(), bizNo);
        relation.setStatus("GRANTED");
        relation.setGrantedAt(LocalDateTime.now());
        relation.setBizNo(bizNo);
        relationMapper.updateById(relation);
        return toRecord(relation, loadUsers(Arrays.asList(
                relation.getInviterUserId(), relation.getInviteeUserId())));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminReferralVO.Record voidRecord(Long id) {
        requireAdmin();
        ReferralRelation relation = id == null ? null : relationMapper.selectById(id);
        if (relation == null || !"PENDING".equals(relation.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        relation.setStatus("VOID");
        relation.setGrantedAt(null);
        relationMapper.updateById(relation);
        return toRecord(relation, loadUsers(Arrays.asList(
                relation.getInviterUserId(), relation.getInviteeUserId())));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminReferralVO.Rule saveRules(AdminReferralRuleSaveRequest request) {
        requireAdmin();
        validateRules(request);
        ReferralRule rule = currentRule();
        boolean create = rule == null;
        if (create) {
            rule = new ReferralRule();
        }
        rule.setEnabled(request.getEnabled() ? 1 : 0);
        rule.setInviterReward(request.getInviterReward().setScale(2, java.math.RoundingMode.HALF_UP));
        rule.setInviteeReward(request.getInviteeReward().setScale(2, java.math.RoundingMode.HALF_UP));
        rule.setRewardCondition(request.getCondition());
        rule.setValidDays(request.getValidDays());
        rule.setMaxInvites(request.getMaxInvites());
        rule.setLinkDomain(request.getLinkDomain().trim());
        rule.setPosterEnabled(Boolean.TRUE.equals(request.getPosterEnabled()) ? 1 : 0);
        rule.setRemark(request.getRemark() == null ? "" : request.getRemark().trim());
        if (create) {
            ruleMapper.insert(rule);
        } else {
            ruleMapper.updateById(rule);
        }
        return toRule(rule);
    }

    private AdminReferralVO.Stats buildStats() {
        List<ReferralRelation> all = relationMapper.selectList(null);
        if (all == null || all.isEmpty()) {
            return new AdminReferralVO.Stats();
        }
        long granted = all.stream().filter(row -> "GRANTED".equals(row.getStatus())).count();
        long pending = all.stream().filter(row -> "PENDING".equals(row.getStatus())).count();
        BigDecimal rewardPaid = all.stream()
                .filter(row -> "GRANTED".equals(row.getStatus()))
                .map(row -> row.getReward() == null ? BigDecimal.ZERO : row.getReward())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        AdminReferralVO.Stats stats = new AdminReferralVO.Stats();
        stats.setTotal(all.size());
        stats.setGranted(granted);
        stats.setPending(pending);
        stats.setRewardPaid(rewardPaid);
        return stats;
    }

    private ReferralRule currentRule() {
        ReferralRule rule = ruleMapper.selectOne(new LambdaQueryWrapper<ReferralRule>()
                .orderByAsc(ReferralRule::getId).last("LIMIT 1"));
        return rule;
    }

    private void validateRules(AdminReferralRuleSaveRequest request) {
        if (request == null
                || request.getEnabled() == null
                || request.getInviterReward() == null
                || request.getInviteeReward() == null
                || request.getInviterReward().compareTo(BigDecimal.ZERO) < 0
                || request.getInviteeReward().compareTo(BigDecimal.ZERO) < 0
                || request.getInviterReward().add(request.getInviteeReward()).compareTo(BigDecimal.ZERO) == 0
                || !CONDITIONS.contains(request.getCondition())
                || request.getValidDays() == null
                || request.getValidDays() < 1
                || request.getValidDays() > 365
                || request.getMaxInvites() == null
                || request.getMaxInvites() < 1
                || request.getMaxInvites() > 1000
                || !StringUtils.hasText(request.getLinkDomain())
                || !(request.getLinkDomain().startsWith("http://") || request.getLinkDomain().startsWith("https://"))) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
    }

    private String normalizeStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        return STATUSES.contains(normalized) ? normalized : null;
    }

    private List<Long> findUserIds(String likeKeyword) {
        List<SysUser> users = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getId)
                .and(wrapper -> wrapper.like(SysUser::getUsername, likeKeyword)
                        .or().like(SysUser::getNickname, likeKeyword))
                .orderByAsc(SysUser::getId)
                .last("LIMIT " + MAX_USER_FILTER));
        return users.stream().map(SysUser::getId).collect(Collectors.toList());
    }

    private Map<Long, SysUser> loadUsers(List<Long> ids) {
        List<Long> userIds = ids == null ? Collections.emptyList() : ids.stream()
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, SysUser> result = new HashMap<>();
        for (SysUser user : sysUserMapper.selectBatchIds(userIds)) {
            result.put(user.getId(), user);
        }
        return result;
    }

    private AdminReferralVO.Record toRecord(ReferralRelation row, Map<Long, SysUser> users) {
        SysUser inviter = users.get(row.getInviterUserId());
        SysUser invitee = users.get(row.getInviteeUserId());
        AdminReferralVO.Record vo = new AdminReferralVO.Record();
        vo.setId(row.getId());
        vo.setInviter(displayName(inviter));
        vo.setInviterUsername(inviter == null ? null : inviter.getUsername());
        vo.setInvitee(displayName(invitee));
        vo.setInviteeUsername(invitee == null ? null : invitee.getUsername());
        vo.setChannel(row.getChannel());
        vo.setStatus(row.getStatus());
        vo.setReward(row.getReward() == null ? BigDecimal.ZERO : row.getReward());
        vo.setRegisteredAt(format(row.getRegisteredAt()));
        vo.setGrantedAt(format(row.getGrantedAt()));
        vo.setNote(row.getNote());
        return vo;
    }

    private AdminReferralVO.Rule toRule(ReferralRule rule) {
        AdminReferralVO.Rule vo = new AdminReferralVO.Rule();
        if (rule == null) {
            vo.setEnabled(true);
            vo.setInviterReward(new BigDecimal("20.00"));
            vo.setInviteeReward(new BigDecimal("10.00"));
            vo.setCondition("FIRST_PAY");
            vo.setValidDays(30);
            vo.setMaxInvites(50);
            vo.setLinkDomain("https://lingxi.ai/invite");
            vo.setPosterEnabled(true);
            vo.setRemark("奖励在满足条件后自动发放，也可在推荐记录中手动补发或作废。");
            return vo;
        }
        vo.setEnabled(rule.getEnabled() != null && rule.getEnabled() == 1);
        vo.setInviterReward(rule.getInviterReward() == null ? BigDecimal.ZERO : rule.getInviterReward());
        vo.setInviteeReward(rule.getInviteeReward() == null ? BigDecimal.ZERO : rule.getInviteeReward());
        vo.setCondition(rule.getRewardCondition());
        vo.setValidDays(rule.getValidDays() == null ? 30 : rule.getValidDays());
        vo.setMaxInvites(rule.getMaxInvites() == null ? 50 : rule.getMaxInvites());
        vo.setLinkDomain(rule.getLinkDomain());
        vo.setPosterEnabled(rule.getPosterEnabled() != null && rule.getPosterEnabled() == 1);
        vo.setRemark(rule.getRemark());
        vo.setUpdatedAt(format(rule.getUpdatedAt()));
        return vo;
    }

    private String displayName(SysUser user) {
        if (user == null) {
            return "用户 -";
        }
        return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
    }

    private String format(LocalDateTime time) {
        return time == null ? "" : time.format(TIME_FORMATTER);
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }
}
