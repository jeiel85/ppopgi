package com.jeiel85.ppopgi.view

import com.jeiel85.ppopgi.core.Family
import com.jeiel85.ppopgi.core.Gear
import com.jeiel85.ppopgi.core.Goal
import com.jeiel85.ppopgi.core.Kind
import com.jeiel85.ppopgi.core.Part
import com.jeiel85.ppopgi.core.Trick
import com.jeiel85.ppopgi.core.Watch

/** Names and what things do, in Korean. */
object Words {
    private val toys = listOf("새우", "병아리", "완두콩", "박쥐", "문어", "두꺼비", "만두", "유령", "복어", "곰", "감자", "호박", "고래", "멧돼지", "가마솥", "설인")
    fun name(k: Kind) = toys[k.ordinal]
    fun name(f: Family) = when (f) { Family.SEA -> "바다"; Family.WOOD -> "숲"; Family.KITCHEN -> "부엌"; Family.NIGHT -> "밤" }
    fun name(p: Part) = when (p) {
        Part.WIDE -> "넓은 집게"; Part.MOTOR -> "센 모터"; Part.COOLER -> "선풍기"; Part.COIN -> "덤 동전"; Part.LOW -> "낮은 칸막이"; Part.HOPPER -> "인형 깔때기"; Part.SPRING -> "용수철"; Part.MAGNET -> "자석"
        Part.SEA -> "고기 그물"; Part.WOOD -> "참나무 배지"; Part.KITCHEN -> "앞치마"; Part.NIGHT -> "손전등"; Part.TWINS -> "쌍둥이 새"; Part.TINY -> "꼬마 장갑"; Part.BIG -> "큰 장갑"; Part.EMPTY -> "빈손 나방"; Part.LAST -> "알람 시계"; Part.FIRST -> "새벽 닭"; Part.GILD -> "금칠 붓"; Part.TRIO -> "세 알 목걸이"
    }
    fun effect(p: Part) = when (p) {
        Part.WIDE -> "집게가 13% 커져요"; Part.MOTOR -> "28% 더 무겁게 들어요"; Part.COOLER -> "집게 힘이 35% 오래가요"; Part.COIN -> "판마다 한 번 더 뽑아요"; Part.LOW -> "칸막이가 낮아져요"; Part.HOPPER -> "인형이 더 많이 쏟아져요"; Part.SPRING -> "뽑고 나면 인형이 튀어 올라요"; Part.MAGNET -> "내려갈 때 인형을 끌어와요"
        Part.SEA -> "바다 인형마다 곱하기 +1"; Part.WOOD -> "숲 인형마다 곱하기 +1"; Part.KITCHEN -> "부엌 인형마다 곱하기 +1"; Part.NIGHT -> "밤 인형마다 곱하기 +1"; Part.TWINS -> "같은 인형끼리 곱하기 +3"; Part.TINY -> "작은 인형이 8점씩 비싸요"; Part.BIG -> "큰 인형이 50% 비싸요"
        Part.EMPTY -> "빈손 다음번에 곱하기 +4"; Part.LAST -> "마지막 뽑기는 점수가 두 배"; Part.FIRST -> "판의 첫 뽑기에 곱하기 +3"; Part.GILD -> "금 인형이 자주 나와요"; Part.TRIO -> "셋 넘게 뽑으면 점수 1.5배"
    }
    fun name(t: Trick) = when (t) { Trick.NONE -> ""; Trick.HEAVY -> "무거운 솜"; Trick.SMALL -> "작은 집게"; Trick.SLIPPERY -> "비누칠"; Trick.FEWER -> "동전 꿀꺽"; Trick.WINDY -> "풀무질" }
    fun effect(t: Trick) = when (t) { Trick.NONE -> ""; Trick.HEAVY -> "인형이 30% 무거워요"; Trick.SMALL -> "집게가 작아졌어요"; Trick.SLIPPERY -> "집게 힘이 빨리 빠져요"; Trick.FEWER -> "뽑기가 한 번 줄었어요"; Trick.WINDY -> "바람에 집게가 흔들려요" }
    fun goal(g: Goal) = when (g) {
        Goal.OUT_10 -> "인형 ${g.need}개 뽑기"; Goal.OUT_80 -> "한 번 놀 때 인형 ${g.need}개 뽑기"; Goal.HAND_3, Goal.HAND_5, Goal.HAND_7 -> "한 번에 ${g.need}개 뽑기"
        Goal.CLEAR_2, Goal.CLEAR_4, Goal.CLEAR_6, Goal.CLEAR_8, Goal.CLEAR_10 -> "${g.need}판까지 깨기"; Goal.TWINS_3 -> "같은 인형 둘을 한 번에 뽑기 ${g.need}번"; Goal.TRIPLE_1 -> "같은 인형 셋을 한 번에 뽑기"
        Goal.WORTH_100, Goal.WORTH_500, Goal.WORTH_2000, Goal.WORTH_9000 -> "한 번 뽑아 ${commas(g.need)}점 내기"; Goal.BIG_5 -> "큰 인형 ${g.need}개 뽑기"; Goal.HUGE_3 -> "아주 큰 인형 ${g.need}개 뽑기"; Goal.GOLD_1 -> "금 인형 뽑기"
        Goal.PARTS_3 -> "부품 ${g.need}가지 달기"; Goal.LEVEL_3 -> "부품 하나를 ${g.need}단까지 올리기"; Goal.TICKET_15 -> "표 ${g.need}장 들고 있기"; Goal.SPARE_3 -> "뽑기 ${Watch.SPARE}번 남기고 깨기 ${g.need}번"
        Goal.SEA_20 -> "바다 인형 ${g.need}개 뽑기"; Goal.NIGHT_30 -> "밤 인형 ${g.need}개 뽑기"; Goal.FOUR_1 -> "네 무리를 한 번에 뽑기"; Goal.FOUND_16 -> "인형 ${g.need}가지 모두 뽑아 보기"
        Goal.TRICK_4, Goal.TRICK_12 -> "주인이 심술부린 판 ${g.need}번 깨기"; Goal.SAFE_4 -> "하나도 안 놓치고 ${g.need}번 내리 뽑기"
    }
    fun name(g: Gear) = when (g) { Gear.OIL -> "기름칠"; Gear.PURSE -> "표 지갑"; Gear.THUMB -> "엄지 방석"; Gear.LUCK -> "말굽"; Gear.TILL -> "금전 등록기" }
    fun effect(g: Gear, l: Int) = when (g) { Gear.OIL -> "처음부터 ${l * 15}% 더 들어요"; Gear.PURSE -> "표 ${l}장을 들고 시작해요"; Gear.THUMB -> "첫 판에 ${l}번 더 뽑아요"; Gear.LUCK -> "금 인형이 ${l}% 더 나와요"; Gear.TILL -> "동전을 ${l * 20}% 더 받아요" }
}
