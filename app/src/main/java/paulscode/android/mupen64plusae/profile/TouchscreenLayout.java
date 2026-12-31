package paulscode.android.mupen64plusae.profile;

import android.content.Context;
import android.content.res.Configuration;

import java.util.ArrayList;

import paulscode.android.mupen64plusae.persistent.ConfigFile;

/**
 * A touchscreen profile as seen in portrait, where buttons can have their own places and sizes.
 * Until one is changed, portrait uses the landscape layout. Everything else in the profile, such as
 * sensor settings, is shared.
 */
public final class TouchscreenLayout extends Profile
{
    private static final String PREFIX = "portrait-";
    /** Set once portrait has its own layout */
    private static final String KEY_SEPARATE = "portraitLayout";

    private final Profile mProfile;

    private TouchscreenLayout( Profile profile )
    {
        super( profile.isBuiltin, profile.name, profile.comment );
        mProfile = profile;
    }

    public static boolean isPortrait( Context context )
    {
        return context.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
    }

    /** @return The profile with the layout for this orientation. Changes go to the given profile. */
    public static Profile of( Profile profile, boolean portrait )
    {
        return portrait ? new TouchscreenLayout( profile ) : profile;
    }

    private static boolean isLayout( String key )
    {
        return key.endsWith( "-x" ) || key.endsWith( "-y" ) || key.endsWith( "-scale" )
                || key.equals( "separateButtonsAB" ) || key.equals( "separateButtonsC" );
    }

    private boolean isSeparate()
    {
        return mProfile.getBoolean( KEY_SEPARATE, false );
    }

    @Override
    public String get( String key )
    {
        return mProfile.get( isLayout( key ) && isSeparate() ? PREFIX + key : key );
    }

    @Override
    public String get( String key, String defaultValue )
    {
        String value = get( key );
        return value == null ? defaultValue : value;
    }

    @Override
    public void put( String key, String value )
    {
        if( !isLayout( key ) )
        {
            mProfile.put( key, value );
            return;
        }
        if( value.equals( get( key ) ) )
            return;
        if( !isSeparate() )
        {
            // Copy the whole layout, so later landscape changes don't move anything here
            for( String each : new ArrayList<>( mProfile.keys() ) )
            {
                if( isLayout( each ) && !each.startsWith( PREFIX ) )
                    mProfile.put( PREFIX + each, mProfile.get( each ) );
            }
            mProfile.putBoolean( KEY_SEPARATE, true );
        }
        mProfile.put( PREFIX + key, value );
    }

    @Override
    boolean writeTo( ConfigFile config )
    {
        return mProfile.writeTo( config );
    }
}
