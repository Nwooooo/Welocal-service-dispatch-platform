<script setup lang="ts">
import { onLaunch } from '@dcloudio/uni-app'

// Session restore happens in store/auth (storage read at module load);
// pages/index does the role-based redirect on entry.
onLaunch(() => {})
</script>

<style>
page {
  background-color: #f4f6f8;
  color: #1f2d3d;
  font-size: 28rpx;
  font-family: -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Microsoft YaHei', sans-serif;
}

.page {
  padding: 24rpx;
  box-sizing: border-box;
}

.card {
  background: #fff;
  border-radius: 16rpx;
  padding: 28rpx;
  margin-bottom: 24rpx;
  box-shadow: 0 2rpx 12rpx rgba(31, 45, 61, 0.06);
}

.muted {
  color: #8492a6;
  font-size: 24rpx;
}

.btn-primary {
  background: #2c5f7c;
  color: #fff;
  border-radius: 12rpx;
  font-size: 30rpx;
}

.btn-primary[disabled] {
  background: #a8c0cf;
  color: #fff;
}

.btn-plain {
  background: #fff;
  color: #2c5f7c;
  border: 1rpx solid #2c5f7c;
  border-radius: 12rpx;
  font-size: 28rpx;
}

.btn-danger {
  background: #fff;
  color: #c0392b;
  border: 1rpx solid #c0392b;
  border-radius: 12rpx;
  font-size: 28rpx;
}

.field-label {
  display: block;
  margin: 24rpx 0 12rpx;
  font-size: 26rpx;
  color: #475669;
}

.field-input {
  background: #f8fafc;
  border: 1rpx solid #dfe6ec;
  border-radius: 12rpx;
  padding: 20rpx 24rpx;
  font-size: 28rpx;
  box-sizing: border-box;
  width: 100%;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 16rpx;
}

.chip {
  padding: 10rpx 28rpx;
  border-radius: 999rpx;
  background: #fff;
  border: 1rpx solid #dfe6ec;
  color: #475669;
  font-size: 26rpx;
}

.chip-active {
  background: #2c5f7c;
  border-color: #2c5f7c;
  color: #fff;
}

.empty {
  text-align: center;
  color: #8492a6;
  padding: 80rpx 0;
  font-size: 28rpx;
}

.row-between {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16rpx;
}
</style>
