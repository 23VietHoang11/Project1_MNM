package com.example.vigil.pose;

import com.google.mlkit.vision.pose.PoseLandmark;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PoseCalculatorTest {

    @Test
    public void calculateAngle_rightAngle_returns90() {
        double angle = PoseCalculator.calculateAngle(0.0, 10.0, 0.0, 0.0, 10.0, 0.0);
        assertEquals(90.0, angle, 0.001);
    }

    @Test
    public void calculateAngle_straightLine_returns180() {
        double angle = PoseCalculator.calculateAngle(0.0, 0.0, 5.0, 0.0, 10.0, 0.0);
        assertEquals(180.0, angle, 0.001);
    }

    @Test
    public void calculateAngle_zeroAngle_returns0() {
        double angle = PoseCalculator.calculateAngle(10.0, 0.0, 0.0, 0.0, 5.0, 0.0);
        assertEquals(0.0, angle, 0.001);
    }

    @Test
    public void calculateAngle_reflexAngle_normalizedWithin180() {
        double angle1 = PoseCalculator.calculateAngle(1.0, 1.0, 0.0, 0.0, 1.0, -1.0);
        double angle2 = PoseCalculator.calculateAngle(1.0, -1.0, 0.0, 0.0, 1.0, 1.0);
        assertEquals(90.0, angle1, 0.001);
        assertEquals(angle1, angle2, 0.001);
    }

    @Test
    public void getConfig_allExercisesHaveValidThresholds() {
        for (Exercise ex : Exercise.values()) {
            PoseCalculator.PoseConfig leftCfg = PoseCalculator.getConfig(ex, true);
            PoseCalculator.PoseConfig rightCfg = PoseCalculator.getConfig(ex, false);

            assertTrue(leftCfg.extend > leftCfg.contract);
            assertTrue(rightCfg.extend > rightCfg.contract);
            assertEquals(leftCfg.contract, rightCfg.contract, 0.001);
            assertEquals(leftCfg.extend, rightCfg.extend, 0.001);
        }
    }

    @Test
    public void getConfig_pushupAndSquatUseExpectedLandmarks() {
        PoseCalculator.PoseConfig pushupLeft = PoseCalculator.getConfig(Exercise.PUSHUP, true);
        assertEquals(PoseLandmark.LEFT_SHOULDER, pushupLeft.a);
        assertEquals(PoseLandmark.LEFT_ELBOW, pushupLeft.b);
        assertEquals(PoseLandmark.LEFT_WRIST, pushupLeft.c);
        assertEquals(95.0, pushupLeft.contract, 0.001);
        assertEquals(155.0, pushupLeft.extend, 0.001);

        PoseCalculator.PoseConfig squatRight = PoseCalculator.getConfig(Exercise.SQUAT, false);
        assertEquals(PoseLandmark.RIGHT_HIP, squatRight.a);
        assertEquals(PoseLandmark.RIGHT_KNEE, squatRight.b);
        assertEquals(PoseLandmark.RIGHT_ANKLE, squatRight.c);
        assertEquals(105.0, squatRight.contract, 0.001);
        assertEquals(160.0, squatRight.extend, 0.001);
    }

    @Test
    public void isVisible_nullLandmark_returnsFalse() {
        assertFalse(PoseCalculator.isVisible((PoseLandmark) null));
    }

    @Test
    public void initialState_startsAtZero() {
        PoseCalculator calc = new PoseCalculator(Exercise.SQUAT);
        assertEquals(Exercise.SQUAT, calc.getExercise());
        assertEquals(0, calc.getReps());
        assertEquals(0, calc.getHoldSeconds());
        assertEquals(0, calc.getScore());
        assertEquals(0, calc.getAngleNow());
    }
}
