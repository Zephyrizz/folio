package com.folio.core.network

enum class WeiboErrorCategory {
    SESSION_EXPIRED,
    RISK_CHALLENGE,
    SERVICE_PAUSED,
    NO_NETWORK,
    API_ERROR,
}

data class MappedWeiboError(
    val code: String,
    val message: String,
    val category: WeiboErrorCategory,
)

/**
 * Full Chinese error mapping derived from `docs/legacy-baseline/06_error_and_empty_states.md` (§1.3).
 */
object WeiboErrorMapper {

    private val errorMessages: Map<String, String> = mapOf(
        "-100" to "授权已失效，请重新登录账号",
        "-1005" to "触发安全验证，请完成验证后继续",
        "-200" to "网络请求抖动，请稍后重试",
        "10002" to "服务暂停",
        "10006" to "授权过期，请重新授权",
        "10009" to "任务过多，系统繁忙",
        "10010" to "任务超时",
        "10014" to "权限受限",
        "10017" to "请求数据格式不正确",
        "10022" to "IP请求频次超过上限",
        "10023" to "用户请求频次超过上限,请明天再试",
        "10024" to "用户请求特殊接口频次超过上限",
        "20006" to "图片太大",
        "20008" to "内容不能为空",
        "20012" to "字数超过140限制",
        "20015" to "账号、APP或者IP异常，请稍后再试。",
        "20017" to "提交相似的信息",
        "20018" to "包含非法网址",
        "20019" to "内容相同或者没有实名认证，请隔10分钟再进行发布",
        "20020" to "包含广告信息",
        "20021" to "该微博或者提交内容包含非法信息",
        "20031" to "需要验证码,操作太频繁",
        "20034" to "账号被锁，请登录私信查看系统管理员发送的解锁信息",
        "20062" to "安全校验异常，请完成验证后重试",
        "20101" to "该微博已经删除",
        "20104" to "不合法的微博",
        "20171" to "当前微博不支持编辑",
        "20202" to "不合法的评论",
        "20203" to "该评论已被删除",
        "20206" to "只有博主关注的人才能评论",
        "20207" to "博主设置了不允许你评论他的微博",
        "20210" to "只有博主的粉丝才能评论",
        "20212" to "微博限制只有会员和部分用户，并且阳光信用值超过一定值才允许评论发图",
        "20224" to "只有博主才能评论",
        "20503" to "请先关注当前用户",
        "20504" to "不能关注自己",
        "20506" to "已经关注了",
        "20508" to "根据对方的设置，你不能进行此操作",
        "20511" to "已经悄悄关注了",
        "20512" to "你已经把此用户加入黑名单，加关注前请先解除",
        "20513" to "你的关注人数已达上限",
        "20521" to "取消关注过多，请稍后再试",
        "20522" to "还没有关注该用户",
        "20530" to "分组成员数量已超过200个限制",
        "20603" to "分组不存在",
        "20608" to "分组名不能重复",
        "20704" to "该微博已经收藏过了",
        "20705" to "还没有收藏该微博",
        "21301" to "授权过期，请重新授权",
        "21317" to "授权被取消，请重新授权",
        "21321" to "应用请求超过API限制了",
        "21324" to "应用授权异常，请重新登录",
        "21327" to "授权过期，请重新授权",
        "21332" to "授权过期，请重新授权",
        "21335" to "需要高级授权",
        "21602" to "含有敏感词",
        "21923" to "没有找到相关位置信息",
        "23201" to "服务器请求超时",
        "5011031387" to "授权已失效",
        "50113038189" to "登录频繁,请稍后再试",
        "5011031072" to "授权过期，请重新授权",
        "invalid_access_token" to "无效授权，请稍后尝试重新授权",
        "503" to "服务暂停，请稍后尝试",
        "-100000" to "请求失败",
    )

    private val sessionExpiredCodes = setOf(
        "-100", "10006", "21301", "21317", "21327", "21332", "5011031072", "5011031387", "invalid_access_token",
    )

    private val riskChallengeCodes = setOf(
        "-1005", "20031", "20062", "50113038189",
    )

    private val servicePausedCodes = setOf("10002", "503")

    fun map(
        code: String?,
        serverMessage: String? = null,
        httpCode: Int = 200,
    ): MappedWeiboError {
        val normalized = code?.trim()?.takeIf { it.isNotEmpty() }
            ?: when (httpCode) {
                503 -> "503"
                401, 403 -> "-100"
                404, 405 -> "HTTP_$httpCode"
                else -> "-100000"
            }

        val category = when {
            normalized in sessionExpiredCodes || httpCode == 401 -> WeiboErrorCategory.SESSION_EXPIRED
            normalized in riskChallengeCodes -> WeiboErrorCategory.RISK_CHALLENGE
            normalized in servicePausedCodes -> WeiboErrorCategory.SERVICE_PAUSED
            else -> WeiboErrorCategory.API_ERROR
        }

        val message = errorMessages[normalized]
            ?: serverMessage?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (normalized == "HTTP_404" || normalized == "HTTP_405") {
                "接口暂不支持或路径变更 ($normalized)"
            } else {
                "请求失败 ($normalized)"
            }

        return MappedWeiboError(
            code = normalized,
            message = message,
            category = category,
        )
    }

    fun isRiskChallenge(code: String?, bodyText: String? = null): Boolean {
        if (code != null && code.trim() in riskChallengeCodes) return true
        val body = bodyText.orEmpty()
        return body.contains("passport.weibo.com/visitor/visitor", ignoreCase = true) ||
            body.contains("captcha", ignoreCase = true) && body.contains("geetest", ignoreCase = true)
    }

    fun isSessionExpired(code: String?, httpCode: Int, bodyText: String? = null): Boolean {
        if (code != null && code.trim() in sessionExpiredCodes) return true
        if (httpCode == 401) return true
        val body = bodyText.orEmpty()
        return body.contains("passport.weibo.com/sso/signin", ignoreCase = true) ||
            body.contains("weibo.com/login.php", ignoreCase = true)
    }
}
