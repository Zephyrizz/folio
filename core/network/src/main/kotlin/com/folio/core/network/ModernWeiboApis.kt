package com.folio.core.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

enum class ProbeChannel(val label: String) {
    MOBILE_WEB("m.weibo.cn"),
    WEB_AJAX("weibo.com/ajax"),
}

interface WeiboMobileWebApi {
    @GET("api/config")
    suspend fun getConfig(): Response<ResponseBody>

    @GET("feed/friends")
    suspend fun getFriendsTimeline(
        @Query("max_id") maxId: String? = null,
    ): Response<ResponseBody>

    @GET("statuses/show")
    suspend fun showStatus(
        @Query("id") id: String,
    ): Response<ResponseBody>

    @GET("statuses/extend")
    suspend fun extendStatus(
        @Query("id") id: String,
    ): Response<ResponseBody>

    @GET("comments/hotflow")
    suspend fun getHotComments(
        @Query("id") id: String,
        @Query("mid") mid: String,
        @Query("max_id") maxId: String? = null,
        @Query("max_id_type") maxIdType: Int = 0,
    ): Response<ResponseBody>

    @GET("comments/hotFlowChild")
    suspend fun getHotFlowChild(
        @Query("cid") cid: String,
        @Query("max_id") maxId: String? = null,
        @Query("max_id_type") maxIdType: Int = 0,
    ): Response<ResponseBody>

    @GET("api/statuses/repostTimeline")
    suspend fun getRepostTimeline(
        @Query("id") id: String,
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("api/attitudes/show")
    suspend fun getAttitudesShow(
        @Query("id") id: String,
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/comments/create")
    suspend fun createComment(
        @Field("id") id: String,
        @Field("mid") mid: String,
        @Field("content") content: String,
        @Field("st") st: String,
        @Field("picId") picId: String? = null,
        @Field("dualPost") dualPost: Int? = null,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/comments/reply")
    suspend fun replyComment(
        @Field("id") id: String,
        @Field("mid") mid: String,
        @Field("cid") cid: String,
        @Field("content") content: String,
        @Field("st") st: String,
        @Field("picId") picId: String? = null,
        @Field("dualPost") dualPost: Int? = null,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("comments/destroy")
    suspend fun destroyComment(
        @Field("cid") cid: String,
        @Field("st") st: String,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/attitudes/create")
    suspend fun likeStatus(
        @Field("id") id: String,
        @Field("attitude") attitude: String = "heart",
        @Field("st") st: String,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/attitudes/create")
    suspend fun likeComment(
        @Field("id") id: String,
        @Field("attitude") attitude: String = "heart",
        @Field("type") type: String = "comment",
        @Field("st") st: String,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/attitudes/destroy")
    suspend fun cancelLikeComment(
        @Field("id") id: String,
        @Field("attitude") attitude: String = "heart",
        @Field("type") type: String = "comment",
        @Field("st") st: String,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/friendships/create")
    suspend fun followUser(
        @Field("uid") uid: String,
        @Field("st") st: String,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/friendships/destroy")
    suspend fun unfollowUser(
        @Field("uid") uid: String,
        @Field("st") st: String,
    ): Response<ResponseBody>

    @Multipart
    @POST("api/statuses/uploadPic")
    suspend fun uploadPic(
        @Part("type") type: RequestBody,
        @Part pic: MultipartBody.Part,
        @Part("st") st: RequestBody,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/statuses/update")
    suspend fun updateStatus(
        @Field("content") content: String,
        @Field("visible") visible: Int = 1,
        @Field("st") st: String,
        @Field("picId") picId: String? = null,
        @Field("list_id") listId: String? = null,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/statuses/repost")
    suspend fun repostStatus(
        @Field("id") id: String,
        @Field("content") content: String,
        @Field("st") st: String,
        @Field("dualPost") dualPost: Int = 0,
        @Field("picId") picId: String? = null,
    ): Response<ResponseBody>

    @GET("api/container/getIndex")
    suspend fun getContainerIndex(
        @Query("type") type: String? = null,
        @Query("value") value: String? = null,
        @Query("containerid") containerId: String? = null,
        @Query("page") page: Int? = null,
    ): Response<ResponseBody>

    @GET("message/mentionsAt")
    suspend fun getMentionsAt(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("message/mentionsCmt")
    suspend fun getMentionsCmt(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("message/cmt")
    suspend fun getReceivedComments(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("message/myCmt")
    suspend fun getMyComments(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("message/attitude")
    suspend fun getReceivedLikes(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("api/remind/unread")
    suspend fun getUnreadCount(): Response<ResponseBody>

    @GET("api/favorites/list")
    suspend fun getFavorites(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("api/container/button")
    suspend fun triggerContainerButton(
        @Query("request_url") requestUrl: String,
    ): Response<ResponseBody>
}

interface WeiboWebAjaxApi {
    @GET("ajax/side/hotSearch")
    suspend fun getHotSearch(): Response<ResponseBody>

    @GET("ajax/statuses/mineBand")
    suspend fun getHotSearchMine(): Response<ResponseBody>

    @GET("ajax/statuses/entertainment")
    suspend fun getHotSearchEntertainment(): Response<ResponseBody>

    @GET("ajax/statuses/social")
    suspend fun getHotSearchSocial(): Response<ResponseBody>

    @GET("ajax/statuses/technology")
    suspend fun getHotSearchTechnology(): Response<ResponseBody>

    @GET("ajax/statuses/life")
    suspend fun getHotSearchLife(): Response<ResponseBody>

    @GET("ajax/statuses/sport")
    suspend fun getHotSearchSport(): Response<ResponseBody>

    @GET("ajax/statuses/acg")
    suspend fun getHotSearchAcg(): Response<ResponseBody>

    @GET("ajax/feed/allGroups")
    suspend fun getAllGroups(
        @Query("is_new_segment") isNewSegment: Int = 1,
        @Query("fetch_hot") fetchHot: Int = 1,
    ): Response<ResponseBody>

    @GET("ajax/feed/friendstimeline")
    suspend fun getFriendsTimeline(
        @Query("refresh") refresh: Int = 4,
        @Query("count") count: Int = 15,
        @Query("max_id") maxId: String? = null,
    ): Response<ResponseBody>

    @GET("ajax/statuses/show")
    suspend fun showStatus(
        @Query("id") id: String,
        @Query("locale") locale: String = "zh-CN",
        @Query("isGetLongText") isGetLongText: Boolean = true,
    ): Response<ResponseBody>

    @GET("ajax/statuses/longtext")
    suspend fun getLongText(
        @Query("id") id: String,
    ): Response<ResponseBody>

    @GET("ajax/statuses/buildComments")
    suspend fun getComments(
        @Query("id") id: String,
        @Query("is_reload") isReload: Int = 1,
        @Query("is_show_bulletin") isShowBulletin: Int = 2,
        @Query("is_mix") isMix: Int = 0,
        @Query("count") count: Int = 20,
        @Query("fetch_level") fetchLevel: Int = 0,
        @Query("max_id") maxId: String? = null,
        @Query("max_id_type") maxIdType: Int = 0,
        @Query("flow") flow: Int = 0,
        @Query("uid") uid: String? = null,
        @Query("anchor_id") anchorId: String? = null,
        @Query("locale") locale: String = "zh-CN",
    ): Response<ResponseBody>

    @GET("ajax/statuses/buildComments")
    suspend fun getSubComments(
        @Query("id") commentId: String,
        @Query("uid") statusUid: String? = null,
        @Query("is_reload") isReload: Int = 1,
        @Query("is_show_bulletin") isShowBulletin: Int = 2,
        @Query("is_mix") isMix: Int = 1,
        @Query("fetch_level") fetchLevel: Int = 1,
        @Query("count") count: Int = 20,
        @Query("max_id") maxId: String? = null,
        @Query("max_id_type") maxIdType: Int = 0,
        @Query("anchor_id") anchorId: String? = null,
        @Query("locale") locale: String = "zh-CN",
    ): Response<ResponseBody>

    @GET("ajax/statuses/repostTimeline")
    suspend fun getRepostTimeline(
        @Query("id") id: String,
        @Query("page") page: Int = 1,
        @Query("moduleID") moduleId: String = "feed",
    ): Response<ResponseBody>

    @GET("ajax/statuses/likeShow")
    suspend fun getLikeShow(
        @Query("id") id: String,
        @Query("attitude_type") attitudeType: Int = 0,
        @Query("attitude_enable") attitudeEnable: Int = 1,
        @Query("page") page: Int = 1,
        @Query("count") count: Int = 20,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("ajax/comments/create")
    suspend fun createComment(
        @Field("id") id: String,
        @Field("comment") comment: String,
        @Field("is_repost") isRepost: Int = 0,
        @Field("comment_ori") commentOri: Int = 0,
        @Field("is_comment") isComment: Int = 0,
        @Field("pic_id") picId: String? = null,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("ajax/comments/reply")
    suspend fun replyComment(
        @Field("id") id: String,
        @Field("cid") cid: String,
        @Field("comment") comment: String,
        @Field("is_repost") isRepost: Int = 0,
        @Field("without_mention") withoutMention: Int = 0,
        @Field("pic_id") picId: String? = null,
    ): Response<ResponseBody>

    @POST("ajax/statuses/destroy")
    suspend fun destroyStatus(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @POST("ajax/statuses/setTop")
    suspend fun setTopStatus(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @POST("ajax/statuses/modifyVisible")
    suspend fun modifyVisible(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("ajax/statuses/edit")
    suspend fun editStatus(
        @Field("id") id: String,
        @Field("content") content: String,
    ): Response<ResponseBody>

    @GET("ajax/statuses/editHistory")
    suspend fun getEditHistory(
        @Query("mid") mid: String,
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @POST("ajax/statuses/setLike")
    suspend fun setLike(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @POST("ajax/statuses/createFavorites")
    suspend fun createFavorite(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("ajax/statuses/update")
    suspend fun updateStatus(
        @Field("content") content: String,
        @Field("visible") visible: Int = 1,
        @Field("pic_id") picId: String? = null,
        @Field("list_id") listId: String? = null,
        @Field("media") mediaJson: String? = null,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("ajax/statuses/normal_repost")
    suspend fun repostStatus(
        @Field("id") id: String,
        @Field("comment") comment: String,
        @Field("is_comment") isComment: Int = 0,
        @Field("is_comment_base") isCommentBase: Int = 0,
        @Field("pic_id") picId: String? = null,
    ): Response<ResponseBody>

    @GET("ajax/friendships/friends")
    suspend fun getFriends(
        @Query("uid") uid: String,
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("ajax/profile/info")
    suspend fun getProfileInfo(
        @Query("uid") uid: String,
    ): Response<ResponseBody>

    @GET("ajax/feed/groupstimeline")
    suspend fun getGroupTimeline(
        @Query("list_id") listId: String,
        @Query("refresh") refresh: Int = 4,
        @Query("fast_refresh") fastRefresh: Int = 1,
        @Query("count") count: Int = 20,
        @Query("max_id") maxId: String? = null,
    ): Response<ResponseBody>

    @GET("ajax/feed/unreadfriendstimeline")
    suspend fun getUnreadFriendsTimeline(
        @Query("refresh") refresh: Int = 4,
        @Query("count") count: Int = 20,
        @Query("max_id") maxId: String? = null,
    ): Response<ResponseBody>

    @GET("ajax/feed/hottimeline")
    suspend fun getHotTimeline(
        @Query("refresh") refresh: Int = 2,
        @Query("group_id") groupId: String = "102803",
        @Query("containerid") containerId: String = "102803",
        @Query("extparam") extparam: String = "discover|new_feed",
        @Query("max_id") maxId: String? = null,
        @Query("count") count: Int = 15,
    ): Response<ResponseBody>

    @POST("ajax/statuses/cancelLike")
    suspend fun cancelLike(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("ajax/statuses/updateLike")
    suspend fun updateObjectLike(
        @Field("object_id") objectId: String,
        @Field("object_type") objectType: String = "comment",
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("ajax/statuses/destroyLike")
    suspend fun destroyObjectLike(
        @Field("object_id") objectId: String,
        @Field("object_type") objectType: String = "comment",
    ): Response<ResponseBody>

    @POST("ajax/statuses/destoryFavorites")
    suspend fun destroyFavorite(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @GET("ajax/statuses/mentions")
    suspend fun getAtStatuses(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("ajax/comments/mentions")
    suspend fun getAtComments(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("ajax/comments/toMe")
    suspend fun getCommentsToMe(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("ajax/comments/byMe")
    suspend fun getCommentsByMe(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("ajax/statuses/destroyComment")
    suspend fun destroyComment(
        @Field("cid") cid: String,
    ): Response<ResponseBody>

    @GET("ajax/attitudes/toMe")
    suspend fun getAttitudesToMe(
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("ajax/message/attitudes")
    suspend fun getMessageAttitudes(
        @Query("max_id") maxId: String? = null,
    ): Response<ResponseBody>

    @GET("ajax/message/cmt")
    suspend fun getMessageComments(
        @Query("max_id") maxId: String? = null,
    ): Response<ResponseBody>

    @GET("ajax/message/myCmt")
    suspend fun getMessageMyComments(
        @Query("max_id") maxId: String? = null,
    ): Response<ResponseBody>

    @GET("ajax/statuses/config")
    suspend fun getStatusesConfig(): Response<ResponseBody>

    @GET("ajax/statuses/searchTopic")
    suspend fun searchTopic(
        @Query("q") keyword: String,
    ): Response<ResponseBody>

    @GET("ajax/search/suggest")
    suspend fun searchSuggest(
        @Query("q") keyword: String,
    ): Response<ResponseBody>

    @GET("ajax/message/unread")
    suspend fun getUnreadCount(): Response<ResponseBody>

    @FormUrlEncoded
    @POST("ajax/message/remind")
    suspend fun clearRemindUnread(
        @Field("type") type: String,
        @Field("value") value: Int = 0,
    ): Response<ResponseBody>

    @GET("ajax/profile/info")
    suspend fun getProfileInfoByName(
        @Query("screen_name") screenName: String,
    ): Response<ResponseBody>

    @GET("ajax/profile/detail")
    suspend fun getProfileDetail(
        @Query("uid") uid: String,
    ): Response<ResponseBody>

    @GET("ajax/statuses/mymblog")
    suspend fun getUserStatuses(
        @Query("uid") uid: String,
        @Query("page") page: Int = 1,
        @Query("feature") feature: Int = 0,
    ): Response<ResponseBody>

    @GET("ajax/statuses/likelist")
    suspend fun getUserLikeList(
        @Query("uid") uid: String,
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("ajax/statuses/searchProfile")
    suspend fun searchUserStatuses(
        @Query("uid") uid: String,
        @Query("page") page: Int = 1,
        @Query("q") keyword: String,
    ): Response<ResponseBody>

    @GET("ajax/friendships/friends")
    suspend fun getUserFollowers(
        @Query("uid") uid: String,
        @Query("relate") relate: String = "fans",
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @POST("ajax/friendships/create")
    suspend fun followUser(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("ajax/friendships/destory")
    suspend fun unfollowUser(
        @Field("uid") uid: String,
    ): Response<ResponseBody>

    @POST("ajax/friendships/remarkUpdate")
    suspend fun updateRemark(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @POST("ajax/friendships/removeFollower")
    suspend fun removeFollower(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @POST("ajax/statuses/filterUser")
    suspend fun setUserBlock(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @GET("ajax/profile/getGroups")
    suspend fun getProfileGroups(
        @Query("showBilateral") showBilateral: Int = 1,
    ): Response<ResponseBody>

    @GET("ajax/profile/getGroupMembers")
    suspend fun getGroupMembers(
        @Query("list_id") listId: String,
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("ajax/profile/getGroupList")
    suspend fun getUserGroupList(
        @Query("uid") uid: String,
    ): Response<ResponseBody>

    @POST("ajax/profile/createGroup")
    suspend fun createGroup(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @POST("ajax/profile/updateGroup")
    suspend fun updateGroup(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @POST("ajax/profile/destroyGroup")
    suspend fun destroyGroup(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @POST("ajax/profile/setGroup")
    suspend fun setUserGroup(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @POST("ajax/profile/update")
    suspend fun updateProfileInfo(
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @GET("ajax/favorites/all_fav")
    suspend fun getFavorites(
        @Query("page") page: Int = 1,
        @Query("with_total") withTotal: Boolean = true,
    ): Response<ResponseBody>

    @GET("ajax/profile/topicContent")
    suspend fun getFollowedSuperTopics(
        @Query("tabid") tabId: String = "231093_-_chaohua",
        @Query("page") page: Int = 1,
    ): Response<ResponseBody>

    @GET("ajax/profile/getImageWall")
    suspend fun getUserImageWall(
        @Query("uid") uid: String,
        @Query("sinceid") sinceId: String = "0",
        @Query("has_album") hasAlbum: Boolean = true,
    ): Response<ResponseBody>

    @GET("ajax/profile/myhot")
    suspend fun getUserHotStatuses(
        @Query("uid") uid: String,
        @Query("page") page: Int = 1,
        @Query("feature") feature: Int = 2,
    ): Response<ResponseBody>
}

const val WEBIM_SOURCE = "209678993"

interface WeiboChatApi {

    @GET("webim/2/direct_messages/contacts.json")
    suspend fun getContacts(
        @Query("special_source") specialSource: Int = 3,
        @Query("add_virtual_user") addVirtualUser: String = "3,4",
        @Query("is_include_group") isIncludeGroup: Int = 0,
        @Query("need_back") needBack: String = "0,0",
        @Query("is_include_folder") isIncludeFolder: Int = 1,
        @Query("count") count: Int = 50,
        @Query("cursor") cursor: Long? = null,
        @Query("source") source: String = WEBIM_SOURCE,
        @Query("t") timestampMs: Long = System.currentTimeMillis(),
    ): Response<ResponseBody>

    @GET("webim/2/direct_messages/public/contacts.json")
    suspend fun getStrangerContacts(
        @Query("count") count: Int = 50,
        @Query("cursor") cursor: Long = 0L,
        @Query("filter_msg_type") filterMsgType: Int = 1,
        @Query("source") source: String = WEBIM_SOURCE,
        @Query("t") timestampMs: Long = System.currentTimeMillis(),
    ): Response<ResponseBody>

    @GET("webim/2/direct_messages/conversation.json")
    suspend fun getConversation(
        @Query("convert_emoji") convertEmoji: Int = 1,
        @Query("count") count: Int = 20,
        @Query("max_id") maxId: String = "0",
        @Query("uid") uid: String,
        @Query("is_include_group") isIncludeGroup: Int = 0,
        @Query("from_contacts") fromContacts: Int = 1,
        @Query("source") source: String = WEBIM_SOURCE,
        @Query("t") timestampMs: Long = System.currentTimeMillis(),
    ): Response<ResponseBody>

    @GET("webim/2/direct_messages/public/conversation.json")
    suspend fun getStrangerConversation(
        @Query("convert_emoji") convertEmoji: Int = 1,
        @Query("count") count: Int = 20,
        @Query("max_id") maxId: String = "0",
        @Query("uid") uid: String,
        @Query("is_include_group") isIncludeGroup: Int = 0,
        @Query("from_contacts") fromContacts: Int = 1,
        @Query("source") source: String = WEBIM_SOURCE,
        @Query("t") timestampMs: Long = System.currentTimeMillis(),
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("webim/2/direct_messages/new.json")
    suspend fun sendDirectMessage(
        @Field("uid") uid: String,
        @Field("text") text: String,
        @Field("fids") fids: String? = null,
        @Field("media_type") mediaType: Int? = null,
        @Field("extensions") extensions: String? = null,
        @Field("is_encoded") isEncoded: Int = 0,
        @Field("decodetime") decodeTime: Int = 1,
        @Field("source") source: String = WEBIM_SOURCE,
    ): Response<ResponseBody>

    @Multipart
    @POST("webim/uploadx.json")
    suspend fun uploadImage(
        @Query("source") source: String = WEBIM_SOURCE,
        @Query("uid") uid: String,
        @Part file: okhttp3.MultipartBody.Part,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("webim/2/direct_messages/set_unread_count.json")
    suspend fun markConversationRead(
        @Field("is_include_group") isIncludeGroup: Int = 0,
        @Field("type") type: Int = 2,
        @Field("uid") uid: String,
        @Field("source") source: String = WEBIM_SOURCE,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("webim/2/direct_messages/public/set_unread_count.json")
    suspend fun markStrangerConversationRead(
        @Field("is_include_group") isIncludeGroup: Int = 0,
        @Field("type") type: Int = 2,
        @Field("uid") uid: String,
        @Field("source") source: String = WEBIM_SOURCE,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("webim/2/direct_messages/public/reset_unread_count.json")
    suspend fun resetStrangerUnread(
        @Field("source") source: String = WEBIM_SOURCE,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("webim/2/direct_messages/destroy_batch.json")
    suspend fun deleteConversation(
        @Field("uid") uid: String,
        @Field("source") source: String = WEBIM_SOURCE,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("webim/2/direct_messages/public/destroy_batch.json")
    suspend fun deleteStrangerConversation(
        @Field("uid") uid: String,
        @Field("source") source: String = WEBIM_SOURCE,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("webim/2/direct_messages/block_batch.json")
    suspend fun blockDirectMessageUser(
        @Field("uids") uids: String,
        @Field("source") source: String = WEBIM_SOURCE,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("webim/2/direct_messages/unblock_batch.json")
    suspend fun unblockDirectMessageUser(
        @Field("uids") uids: String,
        @Field("source") source: String = WEBIM_SOURCE,
    ): Response<ResponseBody>
}

interface WeiboRemindApi {

    @GET("2/remind/push_count.json")
    suspend fun getPushCount(
        @Query("source") source: String = WEBIM_SOURCE,
        @Query("with_dm_group") withDmGroup: Boolean = true,
        @Query("with_chat_group") withChatGroup: Boolean = false,
        @Query("with_dm_unread") withDmUnread: Int = 1,
        @Query("with_settings") withSettings: Int = 0,
        @Query("sign_val") signVal: String = "newChat",
        @Query("t") timestampMs: Long = System.currentTimeMillis(),
    ): Response<ResponseBody>
}
