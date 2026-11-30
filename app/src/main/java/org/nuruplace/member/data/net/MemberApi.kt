// Retrofit surface for the member app — the versioned API (§3.1). Auth + /me for
// Phase 0; the remaining endpoints (pathway, grow, community, events, giving)
// land as their screens are ported. Suspend functions run on OkHttp's dispatcher.
package org.nuruplace.member.data.net

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import okhttp3.ResponseBody

interface MemberApi {
    @POST("auth/login")
    suspend fun login(@Body body: LoginBody): LoginResponse

    // 204; revokes the refresh token server-side on sign-out.
    @POST("auth/logout")
    suspend fun logout(@Body body: LogoutBody): Unit

    @POST("auth/login/mfa")
    suspend fun completeMfa(@Body body: MfaBody): Session

    @POST("auth/register")
    suspend fun register(@Body body: RegisterBody): Session

    @POST("auth/password/forgot")
    suspend fun forgotPassword(@Body body: ForgotBody): ForgotRes

    @POST("auth/password/reset")
    suspend fun resetPassword(@Body body: ResetBody): Unit

    // Step-up for the broadcast routes: same lockout as login; the returned
    // access token carries pwd_at (and any MFA stamp, carried across).
    @POST("auth/confirm-password")
    suspend fun confirmPassword(@Body body: ConfirmPasswordBody): ConfirmPasswordRes

    @GET("me")
    suspend fun me(): MeResponse

    // PATCH /me — profile self-edit (identity module). Body is a JsonObject so unset
    // fields are OMITTED: the server's strict zod schema rejects explicit nulls
    // (same precedent as reportModuleEngagement). Include row_version (optimistic
    // concurrency) on every call. Wire truth (identity/service.ts updateMe): the
    // response is ONLY {user_id, row_version} — refetch GET /me for the profile.
    @PATCH("me")
    suspend fun updateMe(@Body body: kotlinx.serialization.json.JsonObject): UpdateMeRes

    // --- Pathway (server-authoritative gating §1.9) ---
    // "What needs you today" — the Home rail (HomeDtos.kt HomeNudge).
    @GET("me/home/nudges")
    suspend fun nudges(): NudgesRes

    @GET("me/pathway")
    suspend fun pathway(): PathwaySummary

    @GET("levels/{n}/modules")
    suspend fun levelModules(@Path("n") levelNumber: Int): Envelope<LevelModule>

    // A level's active encouragements in trail order (after_module_sequence,
    // sort_order) — empty until content is authored (iOS LevelDetailView parity).
    @GET("levels/{n}/encouragements")
    suspend fun levelEncouragements(@Path("n") levelNumber: Int): Envelope<LevelEncouragement>

    @GET("modules/{id}")
    suspend fun module(@Path("id") moduleId: String): ModuleDetail

    @POST("modules/{id}/complete")
    suspend fun completeModule(@Path("id") moduleId: String, @Body body: CompleteBody): CompleteResult

    // Standalone reflection (the "Reflect" gate step; persists even for quiz modules,
    // which complete via the quiz not completeModule). Reuses SaveReflectionBody.
    @POST("modules/{id}/reflection")
    suspend fun submitModuleReflection(@Path("id") moduleId: String, @Body body: SaveReflectionBody): Unit

    // The member's saved reflection for a module — `data` is null when none is
    // on the server (iOS MemberAPI.moduleReflection).
    @GET("modules/{id}/reflection")
    suspend fun moduleReflection(@Path("id") moduleId: String): ModuleReflectionEnv

    // --- Module engagement heartbeat (reading/audio/video seconds + resume page) ---
    @GET("modules/{id}/engagement")
    suspend fun moduleEngagement(@Path("id") moduleId: String): ModuleEngagement

    // Body is a JsonObject so null deltas are OMITTED (the server's zod schema
    // rejects an explicit null for its optional numbers).
    @POST("modules/{id}/engagement")
    suspend fun reportModuleEngagement(@Path("id") moduleId: String, @Body body: kotlinx.serialization.json.JsonObject): ModuleEngagement

    @GET("modules/{id}/quiz")
    suspend fun quiz(@Path("id") moduleId: String): AssembledQuiz

    @POST("modules/{id}/quiz/attempts")
    suspend fun submitQuiz(@Path("id") moduleId: String, @Body body: SubmitBody): QuizResult

    @GET("levels/{n}/exam")
    suspend fun levelExam(@Path("n") levelNumber: Int): AssembledExam

    @POST("levels/{n}/exam/attempts")
    suspend fun submitLevelExam(@Path("n") levelNumber: Int, @Body body: SubmitBody): ExamResult

    // This level's mastery out of 100: exam (50) + module quizzes (30) + participation (20).
    @GET("me/levels/{n}/score")
    suspend fun levelScore(@Path("n") levelNumber: Int): LevelScore

    // --- Grow: daily rhythm & Word (§1.7 writes are online-first for now) ---
    @GET("growth/devotional")
    suspend fun devotional(): Devotional

    @POST("growth/devotional/reflection")
    suspend fun saveDevotionalReflection(@Body body: DevotionalReflectionBody): SavedFlag

    @GET("growth/memory-verses")
    suspend fun memoryVerses(): Envelope<MemoryVerseRow>

    @POST("growth/memory-verses/practice")
    suspend fun practiceVerse(@Body body: PracticeBody): Unit

    @GET("growth/plans")
    suspend fun plans(): Envelope<ReadingPlanRow>

    // Up to five personalized plan promos, most-personal-first; each row's
    // plan_id joins against the plan list above. Best-effort on the client — a
    // failure here must leave the Plans page exactly as it was.
    @GET("growth/plans/promos")
    suspend fun planPromos(): PlanPromoEnvelope

    @GET("growth/plans/{id}")
    suspend fun plan(@Path("id") planId: String): ReadingPlanDetail

    @GET("growth/plans/{id}/days/{day}/narration/{part}")
    suspend fun planNarration(@Path("id") planId: String, @Path("day") day: Int, @Path("part") part: String): PlanNarrationManifest

    @Streaming
    @POST("growth/plans/{id}/days/{day}/narration/{part}/{version}/{index}/audio")
    suspend fun planNarrationAudio(@Path("id") planId: String, @Path("day") day: Int, @Path("part") part: String,
        @Path("version") version: String, @Path("index") index: Int): ResponseBody

    // Brian everywhere (owner, 2026-11-30): the other four readers are narrated
    // exactly as plans are — a `{ words, version }` script built server-side
    // from the member's own authorized read, then one audio/mpeg per paragraph.
    // ReaderNarration.kt chooses between them; ReadAloud plays them.
    @GET("modules/{id}/narration")
    suspend fun moduleNarration(@Path("id") moduleId: String): NarrationManifest

    @Streaming
    @POST("modules/{id}/narration/{version}/{index}/audio")
    suspend fun moduleNarrationAudio(@Path("id") moduleId: String, @Path("version") version: String, @Path("index") index: Int): ResponseBody

    @GET("growth/devotional/narration")
    suspend fun devotionalNarration(): NarrationManifest

    @Streaming
    @POST("growth/devotional/narration/{version}/{index}/audio")
    suspend fun devotionalNarrationAudio(@Path("version") version: String, @Path("index") index: Int): ResponseBody

    @GET("me/letters/{id}/narration")
    suspend fun letterNarration(@Path("id") letterId: String): NarrationManifest

    @Streaming
    @POST("me/letters/{id}/narration/{version}/{index}/audio")
    suspend fun letterNarrationAudio(@Path("id") letterId: String, @Path("version") version: String, @Path("index") index: Int): ResponseBody

    @GET("home/liturgy/narration")
    suspend fun liturgyNarration(): NarrationManifest

    @Streaming
    @POST("home/liturgy/narration/{version}/{index}/audio")
    suspend fun liturgyNarrationAudio(@Path("version") version: String, @Path("index") index: Int): ResponseBody

    @POST("growth/plans/{id}/start")
    suspend fun startPlan(@Path("id") planId: String): Unit

    @POST("growth/plans/{id}/complete-day")
    suspend fun completePlanDay(@Path("id") planId: String, @Body body: CompleteDayBody): Unit

    @POST("growth/segments/{id}/complete")
    suspend fun completeSegment(@Path("id") segmentId: String): SegmentCompleteResult

    /** Passage text by reference ("Book C:V" or "Book C:V-V"); server-cached. */
    @GET("scripture")
    suspend fun scripture(@Query("ref") ref: String): ScripturePassage

    @GET("growth/plans/{id}/days/{n}/reflection")
    suspend fun dayReflection(@Path("id") planId: String, @Path("n") dayNumber: Int): PlanDayReflectionEnv

    @POST("growth/plans/{id}/days/{n}/reflection")
    suspend fun saveDayReflection(@Path("id") planId: String, @Path("n") dayNumber: Int, @Body body: SaveReflectionBody): PlanDayReflection

    // --- Talk it Over (shared plan-day conversation) ---
    @GET("growth/plans/{id}/days/{n}/talk")
    suspend fun talkList(@Path("id") planId: String, @Path("n") dayNumber: Int): Envelope<TalkPost>

    @POST("growth/plans/{id}/days/{n}/talk")
    suspend fun talkPost(@Path("id") planId: String, @Path("n") dayNumber: Int, @Body body: TalkPostBody): TalkPost

    @POST("growth/talk/{id}/like")
    suspend fun talkLike(@Path("id") postId: String): TalkLikeRes

    @POST("growth/plans/{id}/days/{n}/talk/assist")
    suspend fun talkAssist(@Path("id") planId: String, @Path("n") dayNumber: Int, @Body body: TalkAssistBody): TalkAssistRes

    // --- Prayer journal (private, §5.4) ---
    @GET("me/prayers")
    suspend fun prayers(): Envelope<PrayerEntry>

    @PUT("me/prayers")
    suspend fun upsertPrayer(@Body body: PrayerUpsertBody): Unit

    @DELETE("me/prayers/{id}")
    suspend fun deletePrayer(@Path("id") entryId: String): Unit

    // --- Selah — My Thoughts (private, §5.4 — no leader/admin read path exists) ---
    @GET("me/thoughts")
    suspend fun thoughts(): Envelope<Thought>

    @GET("me/thoughts/{id}")
    suspend fun thought(@Path("id") thoughtId: String): Thought

    @PUT("me/thoughts")
    suspend fun upsertThought(@Body body: ThoughtUpsertBody): Unit

    @DELETE("me/thoughts/{id}")
    suspend fun deleteThought(@Path("id") thoughtId: String): Unit

    // --- AI Prayer Points (consent-gated, §1.1 — words only, never gates/scores) ---
    @POST("me/prayer/assist")
    suspend fun prayerAssist(@Body body: PrayerAssistBody): PrayerAssistRes

    @POST("me/prayer/points")
    suspend fun prayerPoints(): PrayerPointsRes

    // --- Verse library ---
    @GET("me/verses")
    suspend fun verses(): Envelope<SavedVerse>

    @PUT("me/verses")
    suspend fun saveVerse(@Body body: VerseUpsertBody): Unit

    @DELETE("me/verses/{id}")
    suspend fun deleteVerse(@Path("id") savedVerseId: String): Unit

    // --- Community: Prayer wall (public, opt-in) ---
    @GET("prayer-wall")
    suspend fun prayerWall(@retrofit2.http.Query("sort") sort: String = "latest"): Envelope<PrayerWallPost>

    @GET("prayer-wall/{id}")
    suspend fun prayerWallGet(@Path("id") postId: String): PrayerWallDetail

    @POST("prayer-wall")
    suspend fun createPrayerWallPost(@Body body: CreatePrayerBody): Unit

    @POST("prayer-wall/{id}/reactions")
    suspend fun prayerWallReact(@Path("id") postId: String, @Body body: ReactBody): ReactOn

    @POST("prayer-wall/{id}/comments")
    suspend fun prayerWallComment(@Path("id") postId: String, @Body body: PrayerCommentBody): Unit

    @POST("prayer-wall/{id}/answered")
    suspend fun prayerWallAnswered(@Path("id") postId: String, @Body body: AnsweredBody): Unit

    @DELETE("prayer-wall/{id}")
    suspend fun deletePrayerWallPost(@Path("id") postId: String): Unit

    // --- Ekklesia: the intercessory watch (Prayer Room tab 5, the Home card,
    //     the invitations). Reads are tolerant; writes carry client ids. ---
    @GET("ekklesia")
    suspend fun ekklesia(@retrofit2.http.Query("status") status: String = "active"): EkklesiaOverview

    @GET("ekklesia/summary")
    suspend fun ekklesiaSummary(): EkklesiaSummary

    @POST("ekklesia/join")
    suspend fun ekklesiaJoin(): EkklesiaJoinRes

    @POST("ekklesia/leave")
    suspend fun ekklesiaLeave(): EkklesiaLeaveRes

    @POST("ekklesia/requests")
    suspend fun ekklesiaBring(@Body body: EkklesiaRequestBody): EkklesiaCreateRes

    @GET("ekklesia/requests/{id}")
    suspend fun ekklesiaRequest(@Path("id") requestId: String): EkklesiaRequestDetail

    @DELETE("ekklesia/requests/{id}")
    suspend fun ekklesiaWithdraw(@Path("id") requestId: String): Unit

    @POST("ekklesia/requests/{id}/intercede")
    suspend fun ekklesiaIntercede(@Path("id") requestId: String): EkklesiaIntercedeRes

    @POST("ekklesia/requests/{id}/updates")
    suspend fun ekklesiaWriteBack(@Path("id") requestId: String, @Body body: EkklesiaUpdateBody): Unit

    @POST("ekklesia/requests/{id}/answered")
    suspend fun ekklesiaAnswered(@Path("id") requestId: String, @Body body: EkklesiaAnsweredBody): Unit

    @POST("ekklesia/requests/{id}/pinned")
    suspend fun ekklesiaPinned(@Path("id") requestId: String, @Body body: EkklesiaPinnedBody): Unit

    // --- Chat ---
    @GET("chat/conversations")
    suspend fun chatInbox(@retrofit2.http.Query("scope") scope: String = "mine"): ChatInbox

    @GET("chat/conversations/{id}")
    suspend fun chatConversation(@Path("id") conversationId: String): ChatThreadDetail

    @POST("chat/conversations/{id}/messages")
    suspend fun sendChatMessage(@Path("id") conversationId: String, @Body body: SendMessageBody): Unit

    // Same endpoint, voice shape (attachment_url + attachment_meta) — see
    // SendVoiceBody in CommunityDtos.kt for why this is a separate method.
    @POST("chat/conversations/{id}/messages")
    suspend fun sendChatVoice(@Path("id") conversationId: String, @Body body: SendVoiceBody): Unit

    @POST("chat/conversations/{id}/read")
    suspend fun markChatRead(@Path("id") conversationId: String): Unit

    // PUT/DELETE chat/conversations/{id}/mute — per-member mute (Chat Redesign
    // C4). Wired from the pastoral ⋮ menu's Mute/Unmute; `muted` then rides
    // back on chatInbox()/chatConversation() rows.
    @PUT("chat/conversations/{id}/mute")
    suspend fun muteChatConversation(@Path("id") conversationId: String, @Body body: MuteConversationBody = MuteConversationBody()): Unit

    @DELETE("chat/conversations/{id}/mute")
    suspend fun unmuteChatConversation(@Path("id") conversationId: String): Unit

    @GET("chat/people")
    suspend fun chatPeople(@retrofit2.http.Query("q") query: String? = null): PeopleRes

    @POST("chat/dms")
    suspend fun createDm(@Body body: DmBody): DmRes

    // --- Chat connections (Chat Redesign C1/C2 backend, C3a client) ---
    // "No unsolicited DMs": createDm above now 403s CONSENT_REQUIRED for a
    // brand-new thread between two ordinary members unless one of these
    // requests was accepted first. Existing threads are unaffected.
    @POST("chat/connections/requests")
    suspend fun requestConnection(@Body body: RequestConnectionBody): RequestConnectionRes

    @GET("chat/connections/requests")
    suspend fun listConnectionRequests(@Query("direction") direction: String): ConnectionRequestsRes

    @POST("chat/connections/requests/{id}/accept")
    suspend fun acceptConnectionRequest(@Path("id") requestId: String): ConnectionRequestDecision

    @POST("chat/connections/requests/{id}/decline")
    suspend fun declineConnectionRequest(@Path("id") requestId: String): ConnectionRequestDecision

    @DELETE("chat/connections/requests/{id}")
    suspend fun cancelConnectionRequest(@Path("id") requestId: String): ConnectionRequestDecision

    @GET("chat/connections")
    suspend fun listConnections(): ConnectionsRes

    @POST("chat/connections/{user_id}/remove")
    suspend fun removeConnection(@Path("user_id") userId: String): ConnectionActionRes

    @POST("chat/connections/{user_id}/block")
    suspend fun blockConnection(@Path("user_id") userId: String): ConnectionActionRes

    @POST("chat/connections/{user_id}/unblock")
    suspend fun unblockConnection(@Path("user_id") userId: String): ConnectionActionRes

    // --- Reading & Social R1 — "Read with a Friend" (spec §3/§6) ---
    // Wire shapes: packages/backend/src/modules/reading-social/{groups,invites}.ts.
    // The public https://pathway.nuruplace.org/join/{token} landing page is
    // server-rendered (publicPage.ts) — the app never fetches it; it only
    // mints the token and hands the URL to the system share sheet.

    @POST("reading/groups")
    suspend fun createOrGetReadingGroup(@Body body: CreateReadingGroupBody): ReadingGroupRow

    @GET("reading/groups")
    suspend fun myReadingGroups(): ReadingGroupsRes

    @GET("reading/groups/{id}")
    suspend fun readingGroup(@Path("id") groupId: String): ReadingGroupRow

    @POST("reading/groups/{id}/archive")
    suspend fun archiveReadingGroup(@Path("id") groupId: String): Unit

    @POST("reading/groups/{id}/leave")
    suspend fun leaveReadingGroup(@Path("id") groupId: String): Unit

    @POST("reading/groups/{id}/invites")
    suspend fun createReadingInvite(@Path("id") groupId: String, @Body body: CreateReadingInviteBody): ReadingInviteRow

    @GET("reading/groups/{id}/invites")
    suspend fun listReadingInvites(@Path("id") groupId: String): ReadingInvitesRes

    @POST("reading/groups/{id}/invites/{invite_id}/revoke")
    suspend fun revokeReadingInvite(@Path("id") groupId: String, @Path("invite_id") inviteId: String): Unit

    @GET("reading/invites/{token}")
    suspend fun readingInvitePreview(@Path("token") token: String): ReadingInvitePreview

    @POST("reading/invites/{token}/accept")
    suspend fun acceptReadingInvite(@Path("token") token: String): ReadingInviteAcceptResult

    @POST("reading/invites/{token}/decline")
    suspend fun declineReadingInvite(@Path("token") token: String): Unit

    // Staff-only (Instructor+ — Students get 403): one message delivered to every
    // active member as an individual DM from the sender. Idempotent on
    // client_mutation_id; returns how many members it reached.
    @POST("chat/broadcast")
    suspend fun broadcast(@Body body: BroadcastBody): BroadcastRes

    // Same step-up gate as the send (§5.3) — a fresh pwd_at is required to read
    // what was sent, not only to send it.
    @GET("chat/broadcasts")
    suspend fun broadcasts(@Query("limit") limit: Int = 4): BroadcastListRes

    @GET("chat/broadcasts/{id}")
    suspend fun broadcastDetail(@Path("id") broadcastId: String): BroadcastDetailRes

    @POST("chat/spaces/{id}/join")
    suspend fun joinChatSpace(@Path("id") conversationId: String): Unit

    // Review-gated join (Chat Redesign C1/C2, already live) — the "My Space"
    // discover flow now goes through this instead of the immediate join above,
    // so a space that requires leader review gets a pending state rather than
    // silent immediate membership.
    @POST("chat/spaces/{id}/join-requests")
    suspend fun requestJoinSpace(@Path("id") conversationId: String, @Body body: RequestJoinSpaceBody): JoinSpaceRequestRes

    // --- My Discipler / Talk with My Pastor (Chat Redesign C3b) ---
    @GET("chat/discipler/conversation")
    suspend fun disciplerConversation(): DisclerConversationRes

    @POST("chat/pastoral")
    suspend fun openPastoralThread(): PastoralOpenRes

    // Pastor/SuperAdmin-facing — password step-up gated (§5.3), same posture
    // as the broadcast routes below.
    @GET("chat/pastoral/inbox")
    suspend fun pastoralInbox(): PastoralInboxRes

    // Side-effect-free "have I ever been assigned as a pastor" probe (Chat
    // Redesign C4). No step-up — lets the Chat tab show the Pastoral Inbox
    // segment to an assigned non-SuperAdmin pastor.
    @GET("chat/pastoral/eligibility")
    suspend fun pastoralEligibility(): PastoralEligibilityRes

    @POST("chat/messages/{id}/reactions")
    suspend fun toggleChatReaction(@Path("id") messageId: String, @Body body: ReactBody): ReactOn

    // Author-only (server 404s otherwise). PATCH sets is_edited = true; DELETE
    // soft-deletes — the message stops coming back on the next chatConversation().
    @PATCH("chat/messages/{id}")
    suspend fun editChatMessage(@Path("id") messageId: String, @Body body: EditMessageBody): EditMessageRes

    @DELETE("chat/messages/{id}")
    suspend fun deleteChatMessage(@Path("id") messageId: String): DeleteMessageRes

    // --- Events / calendar ---
    @GET("calendar")
    suspend fun calendar(@retrofit2.http.Query("from") from: String, @retrofit2.http.Query("to") to: String): Envelope<CalendarOccurrence>

    // Up to 5 soonest curated occurrences for Home — server-capped, sorted; the
    // client must render exactly what arrives (no re-sort/re-cap).
    @GET("home/events")
    suspend fun homeEvents(): Envelope<HomeEventRow>

    @GET("events/{id}")
    suspend fun event(@Path("id") eventId: String): EventDetail

    @POST("events/{id}/rsvp")
    suspend fun rsvp(@Path("id") eventId: String, @Body body: RsvpBody): Unit

    @GET("me/rsvps")
    suspend fun myRsvps(): Envelope<MyRsvp>

    // --- Notification center ---
    /** [limit]: how many rows (the server's default, 50, when null) — the
     *  bells ask for one: `unread` counts every unread notice regardless. */
    @GET("me/notifications")
    suspend fun notifications(@Query("limit") limit: Int? = null): NotificationsRes

    @POST("me/notifications/read")
    suspend fun markNotificationsRead(@Body body: MarkReadBody): Unit

    // Screen-view dwell telemetry batch — best-effort, silent (iOS ScreenTracker parity).
    @POST("me/activity/screens")
    suspend fun screenActivity(@Body body: ScreenActivityBody): Unit

    // --- Giving (online-only, §5.6 — money is never queued) ---
    @GET("giving/history")
    suspend fun givingHistory(): Envelope<GivingRecord>

    /** The rails this member can give with here, their limits, and the
     *  number on file for a prompt (Giving Cycle 1). The Give form draws its
     *  method list from this — never offering a rail the server cannot take. */
    @GET("giving/methods")
    suspend fun givingMethods(): GivingMethodsRes

    @POST("giving/intents")
    suspend fun giving(@Body body: GiveBody): GivingIntentResult

    // Settle an approved PayPal order (order_id = the intent's provider_ref).
    @POST("giving/paypal/capture")
    suspend fun capturePayPal(@Body body: PayPalCaptureBody): PayPalCaptureRes

    @GET("giving/transactions/{id}")
    suspend fun givingDetail(@Path("id") transactionId: String): GivingDetail

    /** "Try again" on one of MY failed gifts (Giving Cycle 3): a new gift with
     *  everything the failed one carried; answered like POST /giving/intents
     *  plus retry_of. 409 GIFT_IN_PROGRESS while a prompt is still waiting. */
    @POST("giving/transactions/{id}/retry")
    suspend fun retryGift(@Path("id") transactionId: String, @Body body: RetryGiftBody): GivingIntentResult

    // --- Profile / growth: scores, gifts, resources, assistant ---
    @GET("me/scores")
    suspend fun scores(): ScoresSummary

    @GET("me/gifts")
    suspend fun myGifts(): MyGifts

    @GET("gifts/questions")
    suspend fun giftQuestions(): GiftQuestionSet

    @POST("gifts/assessments")
    suspend fun submitGifts(@Body body: GiftSubmitBody): MyGifts

    @GET("growth/resources")
    suspend fun resources(): Envelope<ResourceRow>

    @GET("assistant/history")
    suspend fun assistantHistory(): AssistantHistoryRes

    @POST("assistant/chat")
    suspend fun assistantChat(@Body body: AssistantChatBody): AssistantReplyRes

    // --- Home dashboard ---
    @GET("me/rhythm/today")
    suspend fun rhythmToday(): RhythmToday

    @POST("me/rhythm/complete")
    suspend fun completeRhythm(@Body body: RhythmBody): RhythmToday

    @GET("me/home/next-action")
    suspend fun nextAction(): NextActionEnvelope

    @GET("me/home/verse")
    suspend fun homeVerse(): TailoredVerse

    // Nuru's warm daily-greeting line (cached per day server-side).
    @GET("me/home/greeting")
    suspend fun homeGreeting(): DailyGreeting

    // Community reactions on today's shared verse — one per member per day.
    @GET("me/home/verse/reactions")
    suspend fun verseReactions(): VerseReactions

    @POST("me/home/verse/reactions")
    suspend fun reactToVerse(@Body body: VerseReactionBody): VerseReactions

    // The one admin-featured event for the mobile Home (portal toggle; may be null).
    @GET("home/featured-event")
    suspend fun featuredEvent(): FeaturedEventEnv

    // The student's Discipleship Hub — one read-aggregation call (§1.9 pure read).
    @GET("me/discipleship")
    suspend fun discipleship(): DiscipleshipEnv

    // Discipler-facing (Instructor+): roster + one student's dossier. The server
    // enforces the role and disciple-set scope (403 FORBIDDEN_SCOPE outside it);
    // the client only hides the entry point for students.
    @GET("disciples")
    suspend fun disciples(): RosterRes

    @GET("disciples/{id}")
    suspend fun disciple(@Path("id") studentId: String): DossierEnv

    // Copy a private journal prayer onto the wall. Idempotent (re-share returns
    // the existing post). NEVER queued offline — it creates member-visible
    // content, and the server 404s an entry it hasn't synced yet.
    @POST("me/prayers/{id}/share-to-wall")
    suspend fun sharePrayerToWall(@Path("id") entryId: String): ShareToWallRes

    // Certificate PDF — /certificates emits a RELATIVE download_url brokered by
    // the media module; it needs the authed session, so it must be fetched
    // through this client (a browser ACTION_VIEW would 401).
    @retrofit2.http.Streaming
    @GET("media/certificates/{code}")
    suspend fun certificatePdf(@Path("code") code: String): okhttp3.ResponseBody

    // Giving statement / single-gift receipt as PDFs (financial/index.ts:71,88).
    // Fetched through the authed client (never a ?token= browser URL — that
    // would leak the JWT into browser history).
    // One year when asked (Giving Cycle 2: the year on screen); null = the
    // complete record.
    @retrofit2.http.Streaming
    @GET("giving/statement.pdf")
    suspend fun givingStatementPdf(@Query("year") year: Int? = null): okhttp3.ResponseBody

    @retrofit2.http.Streaming
    @GET("giving/transactions/{id}/receipt.pdf")
    suspend fun givingReceiptPdf(@Path("id") txId: String): okhttp3.ResponseBody

    // The partners statement for one year as a PDF (contract 2026-09-25) —
    // pledges and pledge-tied payments only; 404 for a member who was never a
    // partner. Same authed fetch → FileProvider plumbing as the two above.
    @retrofit2.http.Streaming
    @GET("giving/partners/statement.pdf")
    suspend fun partnersStatementPdf(@Query("year") year: Int): okhttp3.ResponseBody

    @GET("me/achievements")
    suspend fun achievements(): Achievements

    // Full badge catalogue (gamification module) — merged with /me/achievements
    // so the profile rail can show locked badges too, as iOS does.
    @GET("badges")
    suspend fun badgesCatalogue(): Envelope<Badge>

    @GET("certificates")
    suspend fun certificates(): Envelope<Certificate>

    // --- Departments: where members serve (docs/PARTNERS_PROGRAMME.md §4, §5) ---
    @GET("departments")
    suspend fun departments(): Envelope<Department>

    @GET("me/departments")
    suspend fun myDepartments(): Envelope<Department>

    @GET("departments/{id}")
    suspend fun department(@Path("id") departmentId: String): Department

    // "I'd like to serve here" — the leader decides. 422 when not open to join.
    @POST("departments/{id}/serve")
    suspend fun requestToServe(@Path("id") departmentId: String): ServeStatus

    // Leave, or withdraw a pending request (204).
    @DELETE("departments/{id}/serve")
    suspend fun leaveDepartment(@Path("id") departmentId: String): Unit

    // Leader-only (403 FORBIDDEN_SCOPE otherwise; the server checks).
    @POST("departments/{id}/posts")
    suspend fun createDepartmentPost(@Path("id") departmentId: String, @Body body: DepartmentPostBody): DepartmentPostCreated

    @DELETE("departments/{id}/posts/{postId}")
    suspend fun deleteDepartmentPost(@Path("id") departmentId: String, @Path("postId") postId: String): Unit

    @POST("departments/{id}/needs")
    suspend fun submitDepartmentNeed(@Path("id") departmentId: String, @Body body: DepartmentNeedBody): DepartmentNeedCreated

    // decision: approve | decline. Not surfaced in the app yet (the request
    // push carries no user_id) — the portal decides; kept for contract parity.
    @POST("departments/{id}/serve-requests/{userId}/{decision}")
    suspend fun decideServeRequest(
        @Path("id") departmentId: String,
        @Path("userId") userId: String,
        @Path("decision") decision: String,
    ): ServeStatus

    // --- Recurring giving schedules ---
    @GET("giving/schedules")
    suspend fun schedules(): Envelope<GivingSchedule>

    /**
     * A Weekly/Monthly choice on Give creates a REAL server-charged schedule —
     * never an intent (docs/PARTNERS_PROGRAMME.md §0, the Android money fix;
     * iOS GivingView.createSchedule parity). Mobile money only (mpesa/airtel).
     * The reply is the created schedule (schedule_id/status/next_run_at/…).
     */
    @POST("giving/schedules")
    suspend fun createSchedule(@Body body: CreateScheduleBody): CreatedScheduleRes

    @POST("giving/schedules/{id}/cancel")
    suspend fun cancelSchedule(@Path("id") scheduleId: String): Unit

    /** Change a recurring gift instead of cancelling it (Giving Cycle 4):
     *  amount, day, number, heads-up — only what changes travels. Answers the
     *  schedule row. 409 SCHEDULE_EXISTS; 422 as a new gift's checks. */
    @PATCH("giving/schedules/{id}")
    suspend fun updateSchedule(@Path("id") scheduleId: String, @Body body: UpdateScheduleBody): GivingSchedule

    /** Pause a running gift myself, until resumed or until a date (Cycle 4). */
    @POST("giving/schedules/{id}/pause")
    suspend fun pauseSchedule(@Path("id") scheduleId: String, @Body body: PauseScheduleBody): ScheduleStateRes

    /**
     * Resume a paused schedule (after repeated collection failures, or the
     * member's own pause). It deliberately does NOT collect the cycle that
     * was missed — money must never surprise anyone. 422 when it is paused
     * with its pledge (resume the pledge).
     */
    @POST("giving/schedules/{id}/resume")
    suspend fun resumeSchedule(@Path("id") scheduleId: String): ScheduleStateRes

    /** May we invite this member today, and with what. The client never decides. */
    @GET("giving/invitation")
    suspend fun partnerInvite(): PartnerInvite

    /** Rendered, not merely decided — this is what the "three times" cap counts. */
    @POST("giving/invitation/{id}/shown")
    suspend fun inviteShown(@Path("id") campaignId: String): Unit

    /** dismissed | declined | opened | gave. `declined` is permanent. */
    @POST("giving/invitation/{id}/outcome")
    suspend fun inviteOutcome(@Path("id") campaignId: String, @Body body: InviteOutcomeBody): Unit

    /** The member's standing as a partner. Recognition, not receipts — and,
     *  since the Partners programme (docs/PARTNERS_PROGRAMME.md §5), also the
     *  membership, tier, pledges[] (with progress) and due[]. */
    @GET("giving/partnership")
    suspend fun partnership(): Partnership

    // --- Partners programme (docs/PARTNERS_PROGRAMME.md §5) ---

    /** Join the programme. No fund, no campaign, no money (spec §1). */
    @POST("giving/partners/join")
    suspend fun joinPartners(@Body body: JoinPartnersBody = JoinPartnersBody()): PartnerMembership

    /** The member's pledges (not cancelled) — a pledge collector's shape
     *  (monthly: changed on the pledge) when Partners isn't loaded. */
    @GET("giving/pledges")
    suspend fun pledges(): Envelope<Pledge>

    @POST("giving/pledges")
    suspend fun createPledge(@Body body: CreatePledgeBody): Pledge

    /** Pause / resume / cancel, change the amount or due day, reminders on/off. */
    @PATCH("giving/pledges/{id}")
    suspend fun updatePledge(@Path("id") pledgeId: String, @Body body: UpdatePledgeBody): Pledge

    /** The pledge plus its payments. */
    @GET("giving/pledges/{id}")
    suspend fun pledge(@Path("id") pledgeId: String): PledgeDetail

    /** "I paid another way" (Giving Cycle 5): pending until the office
     *  confirms. 422 CURRENCY_MISMATCH | INVALID_DATE; 409 CONFLICT (already
     *  told, or five waiting). Online only — never queued. */
    @POST("giving/pledges/{id}/claims")
    suspend fun createClaim(@Path("id") pledgeId: String, @Body body: ClaimBody): PledgeClaim

    /** This pledge's claims, newest first. */
    @GET("giving/pledges/{id}/claims")
    suspend fun pledgeClaims(@Path("id") pledgeId: String): Envelope<PledgeClaim>

    /** By year → by pledge → by fund → payments (JSON; the PDF stays on giving/statement.pdf). */
    @GET("giving/statements")
    suspend fun statements(@Query("year") year: Int? = null): GivingStatement

    // --- Announcements ---
    @GET("me/announcements")
    suspend fun myAnnouncements(): Envelope<MyAnnouncement>

    @GET("announcements/{id}")
    suspend fun announcement(@Path("id") announcementId: String): AnnouncementDetail

    @POST("announcements/{id}/open")
    suspend fun openAnnouncement(@Path("id") announcementId: String): Unit

    @GET("home/featured-announcement")
    suspend fun featuredAnnouncement(): FeaturedAnnouncementEnv

    // --- Event series + buzz posts ---
    @GET("calendar/series")
    suspend fun eventSeries(): Envelope<EventSeries>

    @POST("calendar/series/{id}/follow")
    suspend fun toggleSeriesFollow(@Path("id") seriesId: String): SeriesFollowResult

    @GET("events/{id}/posts")
    suspend fun eventPosts(@Path("id") eventId: String): Envelope<EventPost>

    @POST("events/{id}/posts")
    suspend fun createEventPost(@Path("id") eventId: String, @Body body: EventPostBody): retrofit2.Response<Unit>

    @POST("events/{id}/posts/{postId}/react")
    suspend fun reactToEventPost(@Path("id") eventId: String, @Path("postId") postId: String, @Body body: EventReactBody): EventPostReactionResult

    // --- Home extras ---
    // The backend sends the cell BARE (or null) — no { data } envelope, same
    // shape as welcomeVideo()/radioNowPlaying(). The old FeaturedCellEnv
    // wrapper made this decode null forever (latent since day one).
    @GET("home/featured-cell")
    suspend fun featuredCell(): FeaturedCell?

    @GET("home/disciplers")
    suspend fun disciplers(): Envelope<Discipler>

    // Home's own prayer-wall preview (distinct from the community/prayer-wall
    // feed's general `sort` query) — iOS HomeView.prayerWallHome parity.
    @GET("home/prayer-wall")
    suspend fun prayerWallHome(): Envelope<PrayerWallPost>

    @GET("moments")
    suspend fun moments(): Envelope<Moment>

    @GET("growth/mentor")
    suspend fun mentor(): MentorInfo

    @GET("me/cell-summary")
    suspend fun cellSummary(): CellSummary

    // "Ask to be connected" (EXPERIENCE.md §9.2 #12): 409 already in a cell;
    // 422 in words for a minor, or when no pastor can receive it.
    @GET("me/cell-connection")
    suspend fun cellConnection(): CellConnectionStatus

    @POST("me/cell-connection")
    suspend fun askCellConnection(@Body body: CellConnectionBody): CellConnectionSent

    // The cell's people. Server-authoritative privacy: the shepherd fields
    // (score/band/attendance/last_seen_days) are only serialized for a caller
    // the server itself judges `can_shepherd` — the client never decides who
    // may see standing, it only renders what arrived.
    @GET("me/cell/members")
    suspend fun cellRoster(): CellRoster

    @GET("me/scores/{pillar}")
    suspend fun scoreDetail(@Path("pillar") pillar: String): ScoreBreakdown

    // --- Home welcome video + media reactions ---
    @GET("home/welcome-video")
    suspend fun welcomeVideo(): WelcomeVideo?

    @POST("media/{id}/reactions")
    suspend fun toggleMediaReaction(@Path("id") mediaAssetId: String, @Body body: MediaReactBody): ReactionToggleResult

    // --- Account: avatar (multipart, field "file", images ≤5 MB) + password ---
    @retrofit2.http.Multipart
    @POST("me/avatar")
    suspend fun uploadAvatar(@retrofit2.http.Part file: okhttp3.MultipartBody.Part): AvatarResult

    // Voice notes (multipart, field "file", AAC .m4a ≤5 MB) → { url } — shared
    // by chat voice messages and prayer-wall voice prayers.
    @retrofit2.http.Multipart
    @POST("me/media/audio")
    suspend fun uploadVoiceNote(@retrofit2.http.Part file: okhttp3.MultipartBody.Part): VoiceUploadRes

    // Post images (multipart, field "file", images ≤5 MB) → { url } — a one-off
    // attachment for composers (event wall "Hype the room" image_url).
    @retrofit2.http.Multipart
    @POST("me/media/image")
    suspend fun uploadPostImage(@retrofit2.http.Part file: okhttp3.MultipartBody.Part): VoiceUploadRes

    // Sunday Letters + AI consent (intelligence layer)
    @GET("me/letters/latest")
    suspend fun latestLetter(): LatestLetterRes

    @GET("me/letters")
    suspend fun letters(): Envelope<PastoralLetter>

    @POST("me/letters/{id}/read")
    suspend fun markLetterRead(@Path("id") letterId: String): LetterReadRes

    // "Keep this letter" (v3): the letter's own `pdf_url`, a path on the API's
    // host (/v1/me/letters/{id}/pdf), resolved by EditorialLetter.pdfUrl — which
    // refuses any other host, because this client signs every request.
    @retrofit2.http.Streaming
    @GET
    suspend fun letterPdf(@retrofit2.http.Url url: String): okhttp3.ResponseBody

    @GET("me/ai")
    suspend fun aiConsent(): AiConsentRes

    @POST("me/ai/consent")
    suspend fun setAiConsent(@Body body: AiConsentBody): AiConsentRes

    // Living curriculum (intelligence Phase 3) — the lesson re-rendered
    // (simple/swahili/story, server-cached per module+style) and "Review with
    // Nuru" composed from the member's latest FAILED quiz attempt.
    @GET("modules/{id}/explain")
    suspend fun explainLesson(@Path("id") moduleId: String, @Query("style") style: String): LessonExplanation

    @POST("modules/{id}/quiz/remediation")
    suspend fun quizRemediation(@Path("id") moduleId: String): QuizRemediationRes

    // Wave 3 — footprints on the trail + Your Walk (all counted, never guessed).
    @GET("modules/{id}/footprints")
    suspend fun moduleFootprints(@Path("id") moduleId: String): FootprintsRes

    @GET("me/walk")
    suspend fun myWalk(): WalkRes

    // Wave 2 — a discipler's voice on the lesson + studying-together presence.
    @POST("modules/{id}/voice-note")
    suspend fun setModuleVoiceNote(@Path("id") moduleId: String, @Body body: VoiceNoteBody): VoiceNoteRes

    @DELETE("modules/{id}/voice-note")
    suspend fun deleteModuleVoiceNote(@Path("id") moduleId: String): kotlinx.serialization.json.JsonObject

    @GET("community/presence")
    suspend fun communityPresence(): CommunityPresence

    // The liturgy Home + community intelligence (Phase 4)
    @GET("home/liturgy")
    suspend fun homeLiturgy(): HomeLiturgy

    // Phase 2 — admin-only, the pastor's own recorded liturgy per band.
    // Backend requireRole("Admin") — Admin or SuperAdmin, narrower than the
    // Instructor+ gate used for module discipler voice notes above. This ONE
    // request both uploads the bytes AND attaches them to `band` (unlike the
    // two-step me/media/audio -> modules/{id}/voice-note pattern) — an
    // upsert; calling it again for the same band replaces the recording.
    @retrofit2.http.Multipart
    @POST("admin/liturgy/recordings/{band}")
    suspend fun uploadLiturgyRecording(
        @Path("band") band: String,
        @retrofit2.http.Part file: okhttp3.MultipartBody.Part,
        @retrofit2.http.Part("duration_sec") durationSec: okhttp3.RequestBody,
    ): LiturgyRecordingUploadRes

    // ALWAYS 7 rows, clock order (sunrise..midnight) — a band with nothing
    // recorded still gets a row, with null audioUrl/durationSec/recordedAt.
    @GET("admin/liturgy/recordings")
    suspend fun liturgyRecordings(): Envelope<LiturgyRecordingStatus>

    @DELETE("admin/liturgy/recordings/{band}")
    suspend fun deleteLiturgyRecording(@Path("band") band: String): DeleteLiturgyRecordingRes

    @GET("home/echo")
    suspend fun homeEcho(): HomeEchoEnvelope

    @GET("community/moments")
    suspend fun communityMoments(): Envelope<CommunityMoment>

    @POST("community/moments/{id}/bless")
    suspend fun blessMoment(@Path("id") momentId: String, @Body body: BlessBody): BlessRes

    @POST("me/password")
    suspend fun changePassword(@Body body: ChangePasswordBody): Unit

    @POST("events/{id}/attendance")
    suspend fun checkInEvent(@Path("id") eventId: String, @Body body: CheckInBody): EventCheckInResult

    // --- Church service attendance (§3.3) ---

    /** Services open for check-in right now — what the scanner screen introduces. */
    @GET("services/open")
    suspend fun openServices(): Envelope<ChurchService>

    /**
     * What the standing door poster (/jc/<code>) means right now. Public —
     * one printed code forever per congregation; the server answers with the
     * day's open service and its scan token, or with when to come back.
     */
    @GET("join/congregation/{code}")
    suspend fun resolveStandingCode(@Path("code") code: String): StandingResolution

    /** Register attendance at a church service. Idempotent on clientScanId. */
    @POST("services/{id}/attendance")
    suspend fun checkInService(
        @Path("id") serviceId: String,
        @Body body: ServiceCheckInBody,
    ): ServiceCheckInResult

    /** The member's streak — current run, longest, breaks and failures. */
    @GET("me/attendance/streak")
    suspend fun attendanceStreak(): AttendanceStreak

    /** Service-by-service history since the first check-in; misses included. */
    @GET("me/attendance")
    suspend fun attendanceHistory(@Query("limit") limit: Int = 30): Envelope<AttendanceHistoryEntry>

    // --- Approximate location sharing (opt-in) ---
    @POST("me/location")
    suspend fun shareLocation(@Body body: LocationBody): Unit

    @DELETE("me/location")
    suspend fun stopSharingLocation(): Unit

    // --- Device registration (FCM push token) ---
    @POST("me/devices")
    suspend fun registerDevice(@Body body: DeviceBody): Unit

    // --- Radio (member player) ---
    @GET("radio/now-playing")
    suspend fun radioNowPlaying(): RadioProgram?

    @GET("radio/programs")
    suspend fun radioPrograms(): List<RadioProgram>

    @GET("radio/programs/{id}")
    suspend fun radioProgram(@Path("id") programId: String): RadioProgram

    // kind ∈ heart | amen | fire; idempotent per client_event_id → same counts on replay.
    @POST("radio/programs/{id}/react")
    suspend fun radioReact(@Path("id") programId: String, @Body body: RadioReactBody): RadioReactRes

    // Bare array on the wire (not enveloped).
    @GET("radio/programs/{id}/comments")
    suspend fun radioComments(@Path("id") programId: String): List<RadioComment>

    @POST("radio/programs/{id}/comments")
    suspend fun addRadioComment(@Path("id") programId: String, @Body body: RadioCommentBody): RadioComment

    // Live-listener presence heartbeat — the player pings this ~every 20s while it
    // is actually playing a live program, so the studio roster shows real names.
    @POST("radio/programs/{id}/listening")
    suspend fun radioListening(@Path("id") programId: String): retrofit2.Response<Unit>

    // --- Nuru Live — viewer surfaces (L2). ---
    @GET("live/now")
    suspend fun getLiveNow(): Envelope<LiveNowRow>

    // Empty body; server just bumps the stream's last-seen-viewer clock.
    @POST("live/streams/{id}/heartbeat")
    suspend fun postLiveHeartbeat(@Path("id") streamId: String): Unit

    @GET("live/recordings")
    suspend fun getLiveRecordings(
        @Query("scope") scope: String? = null,
        @Query("cell_id") cellId: String? = null,
    ): Envelope<LiveRecordingRow>

    // "My Broadcasts" (Live hub taste pass) — recordings the caller started,
    // regardless of scope. Same row shape as GET /live/recordings; recording_id
    // == stream_id (see deleteLiveRecording below).
    @GET("live/recordings/mine")
    suspend fun getMyLiveRecordings(): Envelope<LiveRecordingRow>

    // Broadcaster-only server-side. Idempotent — a repeat delete of an
    // already-gone recording is a no-op, never surfaced as an error to the UI.
    @DELETE("live/recordings/{id}")
    suspend fun deleteLiveRecording(@Path("id") recordingId: String): Unit

    // --- Nuru Live — broadcaster routes (L3). RBAC-gated server-side
    // (live:go — 403 FORBIDDEN_SCOPE if missing); the client only mirrors the
    // gate to hide the UI (permissions.contains("live:go")), never trusts it.
    // 409 CONFLICT means another stream is already running for that scope.
    @POST("live/streams")
    suspend fun postLiveStreams(@Body body: CreateLiveStreamBody): CreatedLiveStream

    // Idempotent — allowed for the starter or a live:manage holder.
    @POST("live/streams/{id}/end")
    suspend fun postLiveStreamEnd(@Path("id") streamId: String): EndedLiveStream

    // --- Nuru Live — L5 interactions (docs/LIVE_INTERACTIVE.md) ---
    // Append-only, server rate-limited to >=1s/user (any emoji) — 204 on
    // success, RATE_LIMITED (429-shaped ApiError) if the caller is too fast.
    @POST("live/streams/{id}/reactions")
    suspend fun postLiveReaction(@Path("id") streamId: String, @Body body: LiveReactionBody): Unit

    // One hand state per (stream, user); idempotent upsert.
    @POST("live/streams/{id}/hand")
    suspend fun postLiveHand(@Path("id") streamId: String, @Body body: LiveHandBody): Unit

    @GET("live/streams/{id}/messages")
    suspend fun getLiveMessages(@Path("id") streamId: String, @Query("since") since: String? = null): LiveMessagesRes

    @POST("live/streams/{id}/messages")
    suspend fun postLiveMessage(@Path("id") streamId: String, @Body body: LiveSendMessageBody): LiveMessageRow

    // One poll for the whole overlay — viewer_count, reactions, recent
    // reactions (ambient particles), raised hands, active guest invites.
    @GET("live/streams/{id}/pulse")
    suspend fun getLivePulse(@Path("id") streamId: String): LivePulse

    // Broadcaster-only server-side (403 FORBIDDEN_SCOPE otherwise); cap 6 active.
    @POST("live/streams/{id}/guests/{userId}")
    suspend fun postLiveGuestInvite(@Path("id") streamId: String, @Path("userId") userId: String): Unit

    // Invitee only — accept/decline a pending invite.
    @POST("live/streams/{id}/guests/respond")
    suspend fun postLiveGuestRespond(@Path("id") streamId: String, @Body body: LiveGuestRespondBody): Unit

    // Broadcaster (remove) or the guest themselves (leave) — idempotent.
    @DELETE("live/streams/{id}/guests/{userId}")
    suspend fun deleteLiveGuest(@Path("id") streamId: String, @Path("userId") userId: String): Unit

    // L6b (docs/LIVE_INTERACTIVE.md) — accepted-guest-only server-side; mints
    // a fresh WHIP publish credential for MY OWN guest slot on this stream.
    @GET("live/streams/{id}/guests/me/ingest")
    suspend fun getLiveGuestIngest(@Path("id") streamId: String): LiveGuestIngest

    // --- Offline sync: ordered mutation replay (§1.7, §3.6) ---
    @POST("sync/push")
    suspend fun syncPush(@Body body: SyncPushBody): SyncPushResult

    // --- Profile: notification prefs + MFA ---
    @GET("me/notification-preferences")
    suspend fun notificationPreferences(): NotificationPreferences

    @PUT("me/notification-preferences")
    suspend fun updateNotificationPreferences(@Body body: NotificationPreferences): Unit

    @POST("auth/mfa/enroll")
    suspend fun enrollMfa(@Body body: EmptyBody = EmptyBody()): MfaEnrollment

    @POST("auth/mfa/verify")
    suspend fun verifyMfa(@Body body: MfaCodeBody): Unit

    @POST("auth/mfa/disable")
    suspend fun disableMfa(@Body body: MfaCodeBody): Unit
}
