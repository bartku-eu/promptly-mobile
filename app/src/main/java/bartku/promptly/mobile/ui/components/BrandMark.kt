package bartku.promptly.mobile.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import bartku.promptly.mobile.R

@Composable
fun BrandMark(
    size: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = size * 0.28f,
) {
    Image(
        painter = painterResource(R.drawable.promptly_mark),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius)),
    )
}
